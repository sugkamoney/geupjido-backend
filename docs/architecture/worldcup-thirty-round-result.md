# 월드컵 30판 결과 API

- 관련 이슈: [#227](https://github.com/sugkamoney/geupjido-backend/issues/227)
- 입력: [월드컵 개인 결과 입력 기록](worldcup-result-input.md)
- 2026-12-12 `main` 병합과 개발 서버 배포가 완료됐다. 현재 응답 스키마는 [개발 서버 OpenAPI](https://dev-api.geupjido.site/v3/api-docs)에서 확인한다.

## 조회 계약

`GET /api/v1/worldcup/results/30`은 서버가 판단한 **한국 날짜의 오늘**에 대해, 익명 쿠키 `gjd_uid`의 일반 월드컵 첫 30판 결과를 반환한다. 날짜를 클라이언트가 지정하지 않는다. 30판을 마친 뒤 31~60판을 진행해도 첫 30판 결과를 다시 읽는다. 권역 상세의 단지 비교 모드는 여기에 들어가지 않는다. 응답은 `Cache-Control: no-store`다.

쿠키가 없거나 유효하지 않으면 새 쿠키를 만들지 않고 HTTP 404와 `RESULT_NOT_FOUND`를 반환한다. 오늘 일반 월드컵 확정 판이 30판 미만이면 HTTP 409와 `RESULT_NOT_READY`를 반환한다. 30판의 선택과 건너뛰기는 모두 진행 판 수에 포함된다.

예를 들어 첫 30판 중 다른 권역·초기 급지가 다른 대진에서 10판을 선택하고, 높은 초기 급지 쪽을 7판 골랐다면 다음과 같이 반환한다. 나머지 20판을 넘긴 예시다.

```json
{
  "date": "2026-12-12",
  "resultRounds": 30,
  "selectedRounds": 10,
  "skippedRounds": 20,
  "comparableRounds": 10,
  "alignedRounds": 7,
  "differentRounds": 3,
  "sameZoneRounds": 0,
  "sameTierRounds": 0,
  "missingInitialTierRounds": 0,
  "state": "READY",
  "tendency": "ALIGNED",
  "alignedPercent": 70.0,
  "headline": "이번에는 급지 순서와 같은 쪽을 주로 골랐어요"
}
```

`state`가 `INSUFFICIENT`, `ALL_SKIPPED`, `NO_COMPARABLE`이면 `tendency`와 `alignedPercent`는 `null`이다. 1~9판의 같게/다르게 건수는 응답에 남기지만 화면의 비율 막대와 성향 문구는 `state`를 보고 숨긴다.

## 계산 범위

`WorldcupResultInputService`에서 오늘의 확정 판을 읽고 `dailyRoundNumber` 1~30만 사용한다. 비교 가능 판은 다음을 모두 만족한다.

1. 실제로 단지 한쪽을 선택했다.
2. 다른 권역의 단지가 붙은 `CROSS_ZONE` 대진이다.
3. 저장된 카드의 양쪽 `initialTier`가 존재하고 서로 다르다.

초기 급지 숫자가 작은 쪽이 더 높다. 높은 쪽을 골랐으면 `alignedRounds`, 낮은 쪽을 골랐으면 `differentRounds`에 1을 더한다. 분모 `comparableRounds`는 두 수의 합이다. 현재 공개 급지 `zoneTier`나 현재 DB의 급지·가격으로 과거 값을 고치지 않는다.

건너뛰기, 같은 권역, 같은 초기 급지, 초기 급지 누락은 분모에서 제외한다. 응답은 `skippedRounds`, `sameZoneRounds`, `sameTierRounds`, `missingInitialTierRounds`로 각각의 건수를 알려 준다. 한 판은 한 사유에만 센다. 이전 카드에 권역 ID가 없어도 저장된 대진 종류 `WITHIN_ZONE`/`CROSS_ZONE`으로 같은 권역 여부를 판정한다.

| 비교 가능 판 | `state` | 화면 값 |
|---|---|---|
| 10판 이상 | `READY` | `alignedPercent = alignedRounds / comparableRounds × 100`과 `tendency`·`headline` 제공 |
| 1~9판 | `INSUFFICIENT` | 판 수와 표본 부족 안내만 제공. 비율·성향은 `null` |
| 0판, 30판 모두 넘김 | `ALL_SKIPPED` | 모두 넘김 안내. 비율·성향은 `null` |
| 0판, 선택 기록 있음 | `NO_COMPARABLE` | 비교할 판 없음 안내와 제외 사유. 비율·성향은 `null` |

`READY`에서 비율의 정확한 값이 70% 이상이면 `ALIGNED`, 30% 초과 70% 미만이면 `MIXED`, 30% 이하면 `DIFFERENT`다. 경계는 반올림 전의 분자·분모로 판단한다. 화면에 표시할 비율은 소수 첫째 자리까지 반올림한다. 문구는 각각 “이번에는 급지 순서와 같은 쪽을 주로 골랐어요”, “이번에는 같은 쪽도, 다른 쪽도 골랐어요”, “이번에는 다른 쪽을 주로 골랐어요”다.

## 검증

계산 단위 테스트는 현재 공개 급지와 반대인 초기 급지, 정확히 30%·70%, 비교 가능 판 0·1·9·10, 같은 권역·같은 초기 급지·누락값, 반대쪽이 높은 급지인 대진을 확인한다. API·서비스 테스트는 쿠키 부재, 30판 미완료, 오늘 첫 30판만 사용, 캐시 금지를 확인한다. PostgreSQL·PostGIS 통합 테스트는 29판에서 409, 30판에서 결과, 60판까지 진행한 뒤 재조회, 현재 급지·가격 변경 뒤 동일 응답, 전날 일반 게임·오늘 권역 단지 비교 제외, OpenAPI 경로를 확인한다.
