# 월드컵 누적 내 선택 지도 API

- 관련 이슈: [#233](https://github.com/sugkamoney/geupjido-backend/issues/233)
- 화면 연결: [개발 API 프런트엔드 연동](dev-api-frontend-handoff.md)
- 2026-12-12 `main` 병합과 개발 서버 배포가 완료됐다. 현재 응답 스키마는 [개발 서버 OpenAPI](https://dev-api.geupjido.site/v3/api-docs)에서 확인한다.

## 요청과 응답

`GET /api/v1/worldcup/selections/map`은 익명 방문자 쿠키 `gjd_uid`의 **전체 기간** 선택을 권역별로 누적해 반환한다. 날짜를 지정하지 않으며 30·60판 완료를 기다리지 않는다. 처음 권역 간 대진을 선택한 직후부터 변화한다. 응답은 `Cache-Control: no-store`다.

쿠키가 없거나 유효하지 않아도 HTTP 200과 모든 서비스 권역의 0회 상태를 반환한다. 조회만으로 새 쿠키를 발급하지 않는다. `zones[]`는 지도에 표시되는 활성 지역의 권역을 모두 포함하고, 한 번도 비교하지 않은 권역도 빠뜨리지 않는다. 배열은 지역 표시 순서, 시·구 이름, 권역 이름과 ID 순서다. 지도 경계·좌표·권역 이름은 기존 [지도 API](map-tab-api.md)에서 `zoneId`로 결합한다.

```json
{
  "zones": [
    {
      "zoneId": "zone-a",
      "comparisonCount": 1,
      "selectionCount": 1,
      "selectionRatePercent": 100,
      "band": "LOW_SAMPLE",
      "hasSelection": true
    },
    {
      "zoneId": "zone-b",
      "comparisonCount": 1,
      "selectionCount": 0,
      "selectionRatePercent": 0,
      "band": "LOW_SAMPLE",
      "hasSelection": false
    }
  ]
}
```

위 JSON은 A 권역 단지를 고른 한 대진에 해당하는 **두 권역만 발췌한 예시**다. 실제 응답에는 비교하지 않은 다른 서비스 권역도 `NO_COMPARISON`과 0회로 포함된다. 두 권역의 비교 수가 모두 1이고 선택 수는 선택한 권역만 1이다.

| 필드 | 의미 |
|---|---|
| `comparisonCount` | 해당 권역 단지가 상대와 비교된 누적 판 수 |
| `selectionCount` | 그중 해당 권역 단지를 고른 누적 판 수 |
| `selectionRatePercent` | `selectionCount / comparisonCount × 100`을 정수로 반올림. 비교 0판이면 `null` |
| `band` | 서버가 **반올림 전**의 실제 분자·분모로 정한 지도 표시 단계 |
| `hasSelection` | 한 번이라도 고른 권역인지 여부. `LOW_SAMPLE` 회색 권역의 점 표시 기준 |

## 집계 대상과 표시 단계

기록은 `worldcup_game.mode=GENERAL`, 저장된 대진 종류 `CROSS_ZONE`, 양쪽의 저장된 투표 권역 ID가 서로 다른 **실제 선택**만 사용한다. 한 판에서 양쪽 권역에 `comparisonCount +1`, 선택한 단지의 권역에만 `selectionCount +1` 한다. 건너뛰기, `WITHIN_ZONE`, `ZONE_COMPLEX` 모드는 제외한다. 날짜와 게임 완료 여부, 최근 100건 개인 기록 제한은 적용하지 않는다.

개인 지도는 **내가 실제로 고른 기록**이므로 전체 민심 급지 발행에 사용하는 ‘동일 방문자·날짜·단지 쌍 첫 유효표’ 제한과 집계 목적이 다르다. 한 선택이 발행용 유효표에서 중복으로 제외되더라도 여기에는 실제 선택으로 남을 수 있다. `worldcup_vote.left_zone_id`·`right_zone_id`는 투표 때 저장한 권역 ID이므로, 이후 단지의 현재 권역 연결을 다시 읽지 않는다. 이전 게임 카드에 `zoneId`가 없어도 투표의 권역 ID로 집계한다.

| 비교 수와 실제 선택률 | `band` | 화면 처리 |
|---|---|---|
| 0판 | `NO_COMPARISON` | 비교 없음, 비율 `null` |
| 1~4판 | `LOW_SAMPLE` | 회색. `hasSelection=true`면 선택 경험 점 표시 |
| 5판 이상, 30% 미만 | `BELOW_30` | 낮은 선택률 색 |
| 5판 이상, 30% 이상 70% 미만 | `FROM_30_TO_BELOW_70` | 중간 선택률 색 |
| 5판 이상, 70% 이상 | `AT_LEAST_70` | 높은 선택률 색 |

경계는 표시용 정수 반올림보다 먼저 실제 판 수로 판정한다. 예를 들어 13/44는 화면 숫자가 30%로 반올림되지만 실제 29.5%대이므로 `BELOW_30`이다. 30/43도 화면 숫자가 70%로 반올림되지만 실제 70% 미만이라 중간 단계다. 정확히 30%, 70%는 각각 위쪽 단계다.

## 검증

계산 단위 테스트는 0·1·4·5판, 정확히 30%·70%, 표시 숫자와 단계의 반올림 경계를 확인한다. 로컬 PostgreSQL·PostGIS 통합 테스트는 무쿠키 0회·쿠키 미발급, 지난 날짜와 오늘의 일반 권역 간 선택 누적, 건너뛰기·같은 권역·단지 비교·다른 방문자 제외, 이전 카드의 `zoneId` 누락, 최근 100건을 넘는 110판 누적, OpenAPI 경로를 확인한다.
