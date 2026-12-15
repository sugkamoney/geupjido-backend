#!/usr/bin/env python3
"""빈 E2E 볼륨에서 시드와 실제 월드컵 HTTP 계약을 확인한다."""

import hashlib
import http.cookiejar
import json
import os
import sys
import time
import urllib.error
import urllib.request


BASE_URL = os.environ.get("E2E_BASE_URL", "http://localhost:18080").rstrip("/")
FIXTURE_ZONES = {
    "e2e-seoul-a",
    "e2e-seoul-b",
    "e2e-seoul-c",
    "e2e-gyeonggi-a",
    "e2e-seoul-limited",
    "e2e-seoul-isolated",
}


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def get_json(opener, path, method="GET"):
    request = urllib.request.Request(
        BASE_URL + path,
        data=b"" if method == "POST" else None,
        method=method,
    )
    try:
        with opener.open(request, timeout=10) as response:
            return response.status, dict(response.headers), json.load(response)
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")[:300]
        raise RuntimeError(f"{method} {path}: HTTP {error.code}: {detail}") from error


def wait_until_ready(opener):
    deadline = time.monotonic() + 180
    while time.monotonic() < deadline:
        try:
            status, _, body = get_json(opener, "/actuator/health")
            if status == 200 and body.get("status") == "UP":
                return
        except (OSError, RuntimeError):
            pass
        time.sleep(2)
    raise RuntimeError(f"E2E API({BASE_URL})가 180초 안에 준비되지 않았습니다.")


def check_card(card):
    require(card.get("complexId", "").startswith("e2e-"), "시드 단지 ID가 아닙니다.")
    require(card.get("zoneId") in FIXTURE_ZONES, "시드 권역 ID가 아닙니다.")
    require(card.get("initialTier") is not None, "초기 급지가 없습니다.")
    require(card.get("zoneTier") is not None, "현재 급지가 없습니다.")
    sale = card.get("representativeSale") or {}
    require(sale.get("exclusiveAreaSquareMeters", 0) > 0, "대표 면적이 없습니다.")
    require(sale.get("priceTenThousandWon", 0) > 0, "대표 가격이 없습니다.")
    require(bool(sale.get("contractDate")), "대표 계약일이 없습니다.")


def main():
    opener = urllib.request.build_opener(
        urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar())
    )
    wait_until_ready(opener)

    status, _, api_docs = get_json(opener, "/v3/api-docs")
    require(status == 200, "OpenAPI 문서를 읽을 수 없습니다.")
    require("/api/v1/worldcup/games" in api_docs.get("paths", {}), "게임 API가 OpenAPI에 없습니다.")

    _, _, cities = get_json(opener, "/api/v1/map/cities")
    require(len(cities) == 2, "지도 구·시 시드 수가 다릅니다.")
    bounds = "west=126.8&south=37.3&east=127.8&north=37.9"
    _, _, map_zones = get_json(opener, f"/api/v1/map/zones?{bounds}")
    require({zone["id"] for zone in map_zones} == FIXTURE_ZONES,
            "지도 권역 시드가 월드컵 권역과 다릅니다.")
    _, _, pins = get_json(opener, f"/api/v1/map/complexes?{bounds}")
    require(len(pins) == 22, "지도 단지 핀 수가 다릅니다.")
    require(all(pin.get("location") for pin in pins), "위치가 없는 단지 핀이 있습니다.")
    _, _, detail = get_json(opener, "/api/v1/map/zones/e2e-seoul-a")
    require(detail["polygon"]["type"] == "MultiPolygon", "권역 경계가 유효하지 않습니다.")
    require(len(detail["complexes"]) == 5, "권역 상세 단지 수가 다릅니다.")
    _, _, search = get_json(opener, "/api/v1/map/search?q=%EA%B2%80%EC%A6%9D%EA%B0%80")
    require(any(zone["id"] == "e2e-seoul-a" for zone in search["zones"]),
            "지도 검색에서 시드 권역을 찾지 못했습니다.")

    status, _, zones = get_json(opener, "/api/v1/worldcup/zones")
    require(status == 200, "권역 목록 조회에 실패했습니다.")
    by_id = {zone["zoneId"]: zone for zone in zones}
    require(set(by_id) == FIXTURE_ZONES, "시드 권역 목록이 예상과 다릅니다.")
    for zone_id in FIXTURE_ZONES - {"e2e-seoul-limited", "e2e-seoul-isolated"}:
        require(by_id[zone_id]["canStart"], f"{zone_id}가 시작 가능하지 않습니다.")
        require(by_id[zone_id]["activeComplexCount"] == 5, f"{zone_id} 단지 수가 다릅니다.")
    require(not by_id["e2e-seoul-limited"]["canStart"], "단지 부족 권역이 시작 가능합니다.")
    require(by_id["e2e-seoul-limited"]["activeComplexCount"] == 2, "단지 부족 권역 수가 다릅니다.")
    require(not by_id["e2e-seoul-isolated"]["canStart"], "고립 권역이 시작 가능합니다.")

    _, _, alternatives = get_json(
        opener, "/api/v1/worldcup/zones/e2e-seoul-limited/alternatives"
    )
    require([zone["zoneId"] for zone in alternatives] == ["e2e-seoul-a"],
            "인접 대체 권역이 다릅니다.")
    _, _, alternatives = get_json(
        opener, "/api/v1/worldcup/zones/e2e-seoul-isolated/alternatives"
    )
    require(alternatives == [], "고립 권역에 대체 권역이 있습니다.")

    status, headers, game = get_json(opener, "/api/v1/worldcup/games", "POST")
    require(status == 201, "첫 일반 게임 생성 응답이 201이 아닙니다.")
    require("HttpOnly" in headers.get("Set-Cookie", ""), "익명 쿠키가 HttpOnly가 아닙니다.")
    rounds = game.get("matchups", [])
    require(len(rounds) == 10, "일반 월드컵이 10판이 아닙니다.")
    within = sum(round_["type"] == "WITHIN_ZONE" for round_ in rounds)
    cross = sum(round_["type"] == "CROSS_ZONE" for round_ in rounds)
    require((within, cross) == (4, 6), "일반 월드컵의 같은/다른 권역 구성이 4:6이 아닙니다.")
    for round_ in rounds:
        check_card(round_["left"])
        check_card(round_["right"])
        same_zone = round_["left"]["zoneId"] == round_["right"]["zoneId"]
        require(same_zone == (round_["type"] == "WITHIN_ZONE"), "판 유형과 권역이 다릅니다.")
    fingerprint = hashlib.sha256(
        json.dumps(rounds, sort_keys=True, ensure_ascii=False).encode("utf-8")
    ).hexdigest()

    status, _, zone_game = get_json(
        opener, "/api/v1/worldcup/zones/e2e-seoul-a/games", "POST"
    )
    require(status == 201, "권역 단지 비교 게임이 시작되지 않았습니다.")
    require(len(zone_game.get("matchups", [])) == 10, "권역 단지 비교가 10판이 아닙니다.")
    require(all(round_["type"] == "WITHIN_ZONE" for round_ in zone_game["matchups"]),
            "권역 단지 비교에 다른 권역 대진이 섞였습니다.")

    print("PASS: 격리 시드 6권역·22단지, 지도 진입, 4:6 일반 게임, 권역 단지 비교, 대체 권역, OpenAPI")
    print(f"첫 일반 게임 대진 SHA-256: {fingerprint}")


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"FAIL: {error}", file=sys.stderr)
        raise SystemExit(1) from error
