#!/usr/bin/env python3
"""격리 Compose의 제어 API를 실제 월드컵·지도 조회 API와 함께 검증한다."""

import http.cookiejar
import json
import os
import urllib.error
import urllib.request


BASE_URL = os.environ.get("E2E_BASE_URL", "http://localhost:18080").rstrip("/")


def client():
    return urllib.request.build_opener(
        urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar())
    )


def call(opener, path, method="GET", body=None):
    data = None
    headers = {}
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    elif method in ("POST", "PUT"):
        data = b""
    request = urllib.request.Request(
        BASE_URL + path, data=data, headers=headers, method=method
    )
    try:
        with opener.open(request, timeout=60) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as error:
        raw = error.read()
        return error.code, json.loads(raw) if raw else None


def expect(condition, message):
    if not condition:
        raise AssertionError(message)


def reset(opener):
    status, value = call(opener, "/__e2e/reset", "POST")
    expect(status == 200 and value["fixtureZoneCount"] == 6
           and value["fixtureComplexCount"] == 22, "초기화 또는 시드 보존 실패")


def check_reset_determinism():
    opener = client()
    reset(opener)
    first_status, first_game = call(opener, "/api/v1/worldcup/games", "POST")
    reset(opener)
    second_status, second_game = call(opener, "/api/v1/worldcup/games", "POST")
    expect(first_status == 201 and second_status == 201
           and first_game == second_game,
           "초기화 후 같은 방문자의 첫 대진이 재현되지 않았습니다.")


def set_progress(opener, rounds):
    status, value = call(opener, "/__e2e/visitors/current/progress", "PUT",
                         {"completedRounds": rounds})
    expect(status == 200 and value["completedRounds"] == rounds,
           f"{rounds}판 상태 설정 실패: {value}")
    status, actual = call(opener, "/api/v1/worldcup/progress")
    expect(status == 200 and actual["completedRounds"] == rounds,
           f"{rounds}판 실제 진행 조회 실패: {actual}")


def check_progress_and_limits():
    opener = client()
    reset(opener)
    docs_status, docs = call(opener, "/v3/api-docs")
    expect(docs_status == 200 and
           "/__e2e/visitors/current/progress" in docs["paths"],
           "E2E 제어 API가 OpenAPI에 없습니다.")

    set_progress(opener, 29)
    expect(call(opener, "/api/v1/worldcup/results/30")[0] == 409,
           "29판인데 30판 결과가 공개됐습니다.")
    _, current = call(opener, "/api/v1/worldcup/games/current")
    expect(current["nextRoundNumber"] == 10 and len(current["selections"]) == 9,
           "29판의 다음 대진이 예상과 다릅니다.")
    opposite = current["matchups"][8]["right"]["complexId"]
    status, error = call(opener, "/api/v1/worldcup/games/current/rounds/9/vote",
                         "PUT", {"selectedComplexId": opposite})
    expect(status == 409 and error["code"] == "VOTE_ALREADY_RECORDED",
           "이미 선택한 판의 변경이 거부되지 않았습니다.")

    set_progress(opener, 30)
    expect(call(opener, "/api/v1/worldcup/results/30")[0] == 200,
           "30판 결과를 조회할 수 없습니다.")
    set_progress(opener, 59)
    expect(call(opener, "/api/v1/worldcup/results/60")[0] == 409,
           "59판인데 60판 결과가 공개됐습니다.")
    set_progress(opener, 60)
    expect(call(opener, "/api/v1/worldcup/results/60")[0] == 200,
           "60판 결과를 조회할 수 없습니다.")
    status, error = call(opener, "/api/v1/worldcup/games", "POST")
    expect(status == 429 and error["code"] == "DAILY_GAME_LIMIT_REACHED",
           "하루 6게임 한도가 적용되지 않았습니다.")

    status, error = call(opener, "/__e2e/visitors/current/progress", "PUT",
                         {"completedRounds": 61})
    expect(status == 400 and error["code"] == "E2E_INVALID_REQUEST",
           "잘못된 완료 판 수를 받아들였습니다.")


def check_korean_midnight():
    opener = client()
    reset(opener)
    status, value = call(opener, "/__e2e/clock", "PUT",
                         {"now": "2026-12-15T14:59:59Z"})
    expect(status == 200 and value["koreaDate"] == "2026-12-15",
           "자정 직전 한국 날짜가 다릅니다.")
    set_progress(opener, 1)
    _, value = call(opener, "/__e2e/clock", "PUT",
                    {"now": "2026-12-15T15:00:01Z"})
    expect(value["koreaDate"] == "2026-12-16", "자정 직후 한국 날짜가 다릅니다.")
    status, progress = call(opener, "/api/v1/worldcup/progress")
    expect(status == 200 and progress["completedRounds"] == 0,
           "전날 완료 판이 새 날짜에 포함됐습니다.")
    expect(call(opener, "/api/v1/worldcup/games/current")[0] == 404,
           "전날 미완료 게임이 오늘 게임으로 이어졌습니다.")
    expect(call(opener, "/api/v1/worldcup/games", "POST")[0] == 201,
           "새 한국 날짜에 게임을 시작하지 못했습니다.")


def check_pair_visibility(other_visitors, expected_available):
    opener = client()
    reset(opener)
    status, game = call(opener, "/api/v1/worldcup/games", "POST")
    expect(status == 201, "비율 검증 게임을 시작하지 못했습니다.")
    status, pair = call(opener, "/__e2e/pairs/current/visitors", "PUT",
                        {"otherVisitorCount": other_visitors,
                         "leftChoiceCount": other_visitors})
    expect(status == 200 and pair["roundNumber"] == 1,
           f"다른 방문자 표 설정 실패: {pair}")
    right = game["matchups"][0]["right"]["complexId"]
    status, voted = call(opener, "/api/v1/worldcup/games/current/rounds/1/vote",
                         "PUT", {"selectedComplexId": right})
    result = voted["roundResult"]
    expect(status == 200 and result["available"] == expected_available,
           f"{other_visitors + 1}명 비율 공개 경계 실패: {result}")
    if expected_available:
        expect(result["leftPercent"] == 90 and result["rightPercent"] == 10,
               f"10명 선택 비율이 다릅니다: {result}")


def check_publication():
    opener = client()
    reset(opener)
    next_at = "2026-12-15T06:00:00Z"
    status, _ = call(opener, "/__e2e/publication", "PUT", {
        "zoneId": "e2e-seoul-a", "state": "COLLECTING", "tier": None,
        "validVotes": 49, "participantCount": 9, "crossZoneVotes": 19,
        "nextScheduledAt": next_at,
    })
    expect(status == 200, "모으는 중 상태를 설정하지 못했습니다.")
    _, current = call(opener, "/api/v1/map/status")
    expect(current["voteBasedZoneCount"] == 0 and current["validVoteCount"] == 49
           and current["nextScheduledAt"] == next_at,
           f"모으는 중 지도 상태가 다릅니다: {current}")
    _, detail = call(opener, "/api/v1/map/zones/e2e-seoul-a")
    expect(detail["zone"]["rankingBasis"] == "INITIAL"
           and detail["zone"]["voteTier"] is None,
           "모으는 중 권역이 민심 발행으로 표시됩니다.")

    status, _ = call(opener, "/__e2e/publication", "PUT", {
        "zoneId": "e2e-seoul-a", "state": "PUBLISHED", "tier": 2.4,
        "validVotes": 50, "participantCount": 10, "crossZoneVotes": 20,
        "nextScheduledAt": next_at,
    })
    expect(status == 200, "발행됨 상태를 설정하지 못했습니다.")
    _, current = call(opener, "/api/v1/map/status")
    _, detail = call(opener, "/api/v1/map/zones/e2e-seoul-a")
    expect(current["voteBasedZoneCount"] == 1 and current["validVoteCount"] == 50,
           "발행 후 지도 상태 숫자가 다릅니다.")
    expect(detail["zone"]["rankingBasis"] == "VOTE"
           and detail["zone"]["voteTier"] == 2.4,
           "발행 후 권역 급지가 다릅니다.")
    reset(opener)
    _, current = call(opener, "/api/v1/map/status")
    _, detail = call(opener, "/api/v1/map/zones/e2e-seoul-a")
    expect(current["validVoteCount"] == 0 and current["nextScheduledAt"] is None
           and detail["zone"]["rankingBasis"] == "INITIAL",
           "초기화 후 발행 상태가 남아 있습니다.")


def main():
    check_reset_determinism()
    check_progress_and_limits()
    check_korean_midnight()
    check_pair_visibility(8, False)
    check_pair_visibility(9, True)
    check_publication()
    print("PASS: 초기화 재현, 29/30/59/60판, 중복 선택·하루 한도, 한국 자정, 9/10명 비율, 급지 발행, OpenAPI")


if __name__ == "__main__":
    main()
