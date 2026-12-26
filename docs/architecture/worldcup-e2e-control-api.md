# 월드컵 E2E 제어 API 계약

- 구현 이슈: [#250](https://github.com/sugkamoney/geupjido-backend/issues/250)
- 상위 요청: [#245](https://github.com/sugkamoney/geupjido-backend/issues/245)
- 격리 인스턴스와 고정 시드: [월드컵 E2E 환경](worldcup-e2e-fixture.md)

## 사용 범위

`/__e2e/*`는 `e2e` 프로필에서만 등록된다. 앱 시작 시와 DB를 바꾸는 요청마다 현재 DB가 `geupjido_e2e`인지 확인한다. #246 Compose는 API를 호스트의 `127.0.0.1:18080`에만 연다. 이 경로에는 로그인 인증이 없으므로 인터넷에 노출하지 않는다. 공유 개발·운영 인스턴스에서는 경로 자체가 없다. E2E 인스턴스의 `/v3/api-docs`에는 **E2E 제어** 그룹으로 표시된다.

모든 요청은 순차 실행한다. 제어 시각과 다음 반영 시각은 인스턴스 전체에 적용되며, 다른 테스트가 동시에 설정하면 결과가 달라질 수 있다. 병렬 실행은 각자 독립 Compose 프로젝트와 포트를 사용한다. JSON 요청에는 `Content-Type: application/json`을 보낸다. 응답은 `Cache-Control: no-store`를 사용한다. 오류는 공통 `{"code":"...","message":"..."}` 형식이다.

## 권장 실행 순서

1. `POST /__e2e/reset`으로 게임·투표·집계 상태를 비운다. 고정 시드 권역 6곳과 단지 22곳은 유지된다.
2. 필요하면 `PUT /__e2e/clock`으로 시각을 정한다. 초기 시각은 `2026-12-15T03:00:00Z`(한국 시간 12월 15일 정오)다.
3. 진행 판 수 또는 단지 쌍 선택 수를 설정한다. 일반 월드컵 API와 같은 브라우저 쿠키 저장소를 사용한다.
4. 실제 `/api/v1/worldcup/*`, `/api/v1/map/*` API를 호출해 화면 흐름을 검증한다.
5. 다음 테스트 전에 다시 초기화한다. `reset`은 시각·다음 반영 시각·대진 난수 순서도 초기값으로 되돌린다.

브라우저에 남은 `gjd_uid` 쿠키는 `reset`이 지우지 않는다. 해당 방문자의 DB 게임 기록은 삭제되므로 기존 쿠키로도 초기 상태를 조회할 수 있다. 월드컵 방문자 상태는 PostgreSQL의 게임·선택·건너뛰기 기록을 기준으로 한다. 이 테스트의 Redis는 별도 컨테이너이며 현재 월드컵 방문자 상태를 저장하지 않는다.

## 엔드포인트

| 메서드와 경로 | 요청 | 응답과 효과 |
|---|---|---|
| `POST /__e2e/reset` | 본문 없음 | `now`, `fixtureZoneCount`, `fixtureComplexCount`. 게임·선택·건너뛰기·마지막 60판 결과·권역 표 집계·주간 리포트·급지 발행을 초기화하고 #246 시드를 유지한다. |
| `PUT /__e2e/clock` | `{"now":"2026-12-15T14:59:59Z"}` | `now`, `koreaDate`. `now`는 오프셋을 포함한 ISO-8601 시각이다. 응답 시각은 UTC로 직렬화된다. |
| `PUT /__e2e/visitors/current/progress` | `{"completedRounds":29}` | `visitorId`, `koreaDate`, `completedRounds`, `startedGames`. 현재 방문자의 기존 게임과 마지막 60판 결과를 지우고 실제 게임 서비스로 오늘의 일반 월드컵을 0~60판까지 생성·선택한다. 미완료 게임은 다음 판에서 멈춘다. |
| `PUT /__e2e/pairs/current/visitors` | `{"otherVisitorCount":9,"leftChoiceCount":9}` | `roundNumber`, `leftComplexId`, `rightComplexId`, `otherVisitorCount`, `leftChoiceCount`. 현재 게임의 다음 판에 다른 방문자들의 표를 기록한다. 최대 100명이며 왼쪽 수는 전체 수 이하여야 한다. |
| `PUT /__e2e/publication` | 아래 예시 | `zoneId`, `state`, `tier`, `validVotes`, `participantCount`, `crossZoneVotes`, `lastCompletedAt`, `nextScheduledAt`. #246 권역 한 곳의 집계/급지 상태를 설정한다. |

### 진행 판 수와 하루 한도

`progress`는 호출 브라우저에 `gjd_uid`가 없으면 새 쿠키를 발급한다. 같은 쿠키로 제품 API를 호출해야 한다. 각 게임은 10판이고 생성된 판은 모두 **왼쪽 단지를 선택**한다. `29`는 완료 게임 2개와 9판 선택한 게임 1개, `30`은 완료 게임 3개다. `59`는 완료 게임 5개와 9판 선택한 게임 1개, `60`은 완료 게임 6개다. `60` 이후 새 일반 게임 시작은 실제 일일 한도 응답 `429 DAILY_GAME_LIMIT_REACHED`가 된다. `29` 이후 `/api/v1/worldcup/results/30`은 409, `30` 이후에는 200이다. 60판 결과도 같은 방식으로 확인한다.

29판에서 이미 확정한 9판을 **반대쪽 단지로** 다시 선택하면 실제 제품 API가 `409 VOTE_ALREADY_RECORDED`를 반환한다. 동일 선택 재전송의 멱등 동작은 별개다. `progress`를 다시 설정하면 그 방문자의 기존 게임 기록은 교체된다. 다른 방문자의 기록은 유지된다.

### 한국 자정

한국 시간 `2026-12-15 23:59:59`는 `2026-12-15T14:59:59Z`, 다음 날 `00:00:01`은 `2026-12-15T15:00:01Z`다. 첫 시각에 판을 만든 뒤 두 번째 시각으로 이동하면 `/api/v1/worldcup/progress`의 오늘 완료 수가 0이 되고 전날 미완료 게임은 `/api/v1/worldcup/games/current`에 나타나지 않는다. 같은 방문자에게 새 날의 6게임 한도가 적용된다. 투표·건너뛰기·완료 기록 시각도 앱의 제어 시각을 쓴다. DB 자체 시계나 외부 시스템 시계는 바꾸지 않는다.

### 단지 쌍의 비율 공개

먼저 같은 쿠키로 `POST /api/v1/worldcup/games`를 호출해 다음 판이 있는 게임을 만든다. 제어 API는 그 판의 단지 쌍에 **현재 방문자 외의** 방문자 선택을 넣는다. 예를 들어 `otherVisitorCount=8`을 넣고 현재 방문자가 실제 투표를 하면 9명이라 비율이 비공개다. `otherVisitorCount=9`, `leftChoiceCount=9` 뒤 현재 방문자가 오른쪽을 고르면 10명이 되어 왼쪽 90%·오른쪽 10%가 공개된다. 동일 단지 쌍의 기존 다른 투표가 있으면 `409 E2E_PAIR_HAS_VOTES`이므로 초기화 후 다시 시작한다.

### 급지 상태와 다음 반영 시각

`COLLECTING` 예시:

```json
{"zoneId":"e2e-seoul-a","state":"COLLECTING","tier":null,"validVotes":49,"participantCount":9,"crossZoneVotes":19,"nextScheduledAt":"2026-12-15T06:00:00Z"}
```

`PUBLISHED` 예시:

```json
{"zoneId":"e2e-seoul-a","state":"PUBLISHED","tier":2.4,"validVotes":50,"participantCount":10,"crossZoneVotes":20,"nextScheduledAt":"2026-12-15T06:00:00Z"}
```

`PUBLISHED`에는 1.0~5.9의 소수 첫째 자리 급지와 최소 유효표 50·방문자 10·권역 간 표 20이 필요하다. `COLLECTING`의 `tier`는 `null`이다. `nextScheduledAt`은 현재 시각 이후이거나 `null`이어야 한다. 설정 후 `/api/v1/map/status`의 표·방문자·발행 권역 수·다음 반영 시각과 `/api/v1/map/zones/{zoneId}`의 `rankingBasis`·`voteTier`를 조회한다. 설정할 때마다 **해당 한 권역만 발행된 상태**로 만들고 다른 시드 권역의 발행 상태는 지운다.

이 엔드포인트는 **테스트용 발행 상태 주입**이다. 실제 집계 배치나 발행 판단을 실행하지 않는다. `nextScheduledAt`도 지도 조회에 표시할 값이며 예약 배치를 실행하지 않는다. 실제 급지 발행 알고리즘은 별도 통합 테스트에서 확인한다.

## 오류와 재현 검증

| HTTP 상태·코드 | 조건 |
|---|---|
| `400 E2E_INVALID_REQUEST` | 잘못된 JSON·시각·판 수·방문자 수·권역·발행 수치 |
| `404 E2E_GAME_NOT_FOUND` | 단지 쌍 설정 시 쿠키나 오늘 진행 중인 게임 없음 |
| `409 E2E_GAME_COMPLETED` | 비율을 채울 다음 판이 없음 |
| `409 E2E_PAIR_HAS_VOTES` | 단지 쌍에 이 API가 만든 방문자 외의 표가 이미 있음 |

빈 #246 Compose 환경에서 다음을 실행한다.

```bash
docker compose -f compose.e2e.yml up -d --build --wait
python3 -B scripts/test/worldcup-e2e-control-smoke.py
```

스모크는 실제 PostGIS API로 29/30/59/60판, 중복 선택, 일일 한도, 한국 자정, 비율 9/10명, 모으는 중/발행됨과 초기화, OpenAPI 노출을 확인한다. 같은 입력 순서로 다시 실행할 수 있도록 첫 단계에서 초기화한다. `E2E_BASE_URL`로 다른 격리 인스턴스 주소를 지정할 수 있다. 프런트의 1.1초 전환 및 네트워크 실패 주입은 브라우저 테스트가 맡는다. Secure 쿠키가 필요한 WebKit 검증은 [E2E 환경 문서](worldcup-e2e-fixture.md#webkit의-secure-쿠키를-확인할-때)의 HTTPS 동일 출처 절차를 따른다.
