# 월드컵 60판 성향·4지표 결과 API

- 관련 이슈는 [오늘 결과 #230](https://github.com/sugkamoney/geupjido-backend/issues/230)과 [마지막 완료 결과 #255](https://github.com/sugkamoney/geupjido-backend/issues/255)다.
- 입력 기록: [월드컵 개인 결과 입력](worldcup-result-input.md)
- 30판 결과: [초기 급지 순서 비교](worldcup-thirty-round-result.md)
- 오늘 결과 API는 2026-12-12에 개발 서버에 배포됐다. 배포된 버전의 응답 스키마는 [개발 서버 OpenAPI](https://dev-api.geupjido.site/v3/api-docs)에서 확인한다.

## 조회와 화면 상태

`GET /api/v1/worldcup/results/60`은 서버가 판단한 **한국 날짜의 오늘**에 익명 쿠키 `gjd_uid`로 진행한 일반 월드컵 1~60판 결과를 반환한다. 선택과 건너뛰기를 합쳐 60판을 모두 확정해야 한다. 날짜 쿼리는 받지 않는다. 별도 권역 단지 비교 모드와 전날 게임은 계산하지 않는다. 같은 날 다시 열어도 저장된 게임 카드와 선택으로 다시 계산하므로 현재 공개 급지·단지 가격 변경은 이전 결과에 영향을 주지 않는다.

| 조건 | 응답 |
|---|---|
| 유효한 쿠키와 오늘 일반 월드컵 60판 확정 | HTTP 200, `Cache-Control: no-store` |
| 쿠키 없음 또는 유효하지 않음 | HTTP 404, `RESULT_NOT_FOUND`. 조회 중 새 쿠키를 발급하지 않음 |
| 오늘 확정된 일반 월드컵이 60판 미만 | HTTP 409, `RESULT_NOT_READY` |

한국 시간 0시가 지나면 `date`와 조회 범위가 바뀐다. 이전 날짜 결과는 이 API로 조회하지 않는다. `selectedRounds + skippedRounds = resultRounds = 60`이다. 건너뛴 판은 유형과 지표의 분모에 들어가지 않는다.

### 내 기록에서 마지막 완료 결과 열기

`GET /api/v1/worldcup/results/60/latest`는 같은 익명 쿠키로 가장 최근에 완료한 일반 월드컵 60판 결과를 반환한다. 본문 스키마는 오늘 결과와 같으며, `date`에는 결과를 완료한 한국 날짜가 들어간다. 새날의 진행이 60판에 도달할 때까지 직전 완료 결과를 볼 수 있다.

| 조건 | 응답 |
|---|---|
| 마지막 60판 완료 결과 있음 | HTTP 200, `Cache-Control: no-store` |
| 완료했지만 유형을 뒷받침하는 선택이 없음 | HTTP 200, `representativeType=null`, `shareImageAvailable=false` |
| 쿠키가 없거나 유효하지 않음 또는 60판 완료 이력 없음 | HTTP 404, `RESULT_NOT_FOUND`. 조회 중 새 쿠키를 발급하지 않음 |

`worldcup_latest_sixty_round_result`는 익명 방문자별 한 행을 보관한다. `result_date`는 일반 월드컵에 적용하는 한국 날짜, `completed_at`은 완료 시각, `result`는 계산 결과를 담은 JSONB다. 60번째 선택·넘김과 결과 저장은 같은 트랜잭션에서 이루어진다. 저장된 행은 더 최근 한국 날짜의 결과로만 교체할 수 있다.

결과 행이 아직 없는 방문자가 마지막 결과를 조회하면, 기존 일반 월드컵의 선택·넘김 기록에서 가장 최근의 60판 완료일을 찾는다. 저장된 대진과 당시 선택으로 계산한 결과를 저장한 뒤 반환한다. 조회 중 새 결과가 먼저 저장되면 그 행을 반환한다.

## 응답 계약

| 필드 | 의미 |
|---|---|
| `date` | 결과에 해당하는 한국 날짜 |
| `representativeType`, `representativeLabel` | 대표 성향 코드·한글 이름. 여섯 유형 모두 지지 선택 `m=0`이면 `null` |
| `strength` | 대표 성향의 판별 가능 판 `n≥5`이면서 지지율 `m/n≥70%`면 `CLEAR`, 나머지 대표 유형은 `EARLY`. 대표 유형 없으면 `null` |
| `headline` | 대표 유형 안내 또는 `오늘은 유형을 계산할 만한 선택이 없어요` |
| `shareImageAvailable` | 대표 유형이 있으면 `true`. 모두 `m=0`이면 `false`이므로 성향 이미지 저장을 숨김. 일반 시작 링크는 화면에서 계속 제공 |
| `types[]` | 아래 표 순서의 여섯 유형 각각 `type`, `label`, `eligibleRounds`(`n`), `supportingRounds`(`m`), `score`, `supportPercent` |
| `metrics[]` | 입지·신축·대단지·가치 순서의 네 지표 각각 `metric`, `eligibleRounds`, `supportingRounds`, `minimumRounds`, `state`, `percent` |

`score = (2m-n)/(n+5)`이고 응답 표시는 소수 넷째 자리 반올림이다. `n=0`이면 수식에 따라 `score=0.0000`, `supportPercent=null`이다. 대표 유형 선별은 **반올림 전의 정확한 분자·분모**를 사용한다. `supportPercent`와 `metrics[].percent`는 소수 첫째 자리 반올림이다. 지표의 `eligibleRounds`가 최소 판 수 미만이면 `state=INSUFFICIENT`, `percent=null`이다. 화면은 이 상태를 `— · 비교 판 부족`으로 표시한다. 표본이 충분하고 지지 선택이 0이면 그때의 `0.0%`는 실제 계산 결과다.

여섯 유형의 `m`이 모두 0인 예시 응답의 핵심 부분은 다음과 같다. 이때도 `types` 여섯 건과 `metrics` 네 건의 수치·상태는 그대로 제공된다.

```json
{
  "date": "2026-12-12",
  "resultRounds": 60,
  "selectedRounds": 0,
  "skippedRounds": 60,
  "representativeType": null,
  "representativeLabel": null,
  "strength": null,
  "headline": "오늘은 유형을 계산할 만한 선택이 없어요",
  "shareImageAvailable": false,
  "types": [
    {"type":"LOCATION","label":"입지 근본파","eligibleRounds":0,"supportingRounds":0,"score":0.0000,"supportPercent":null},
    {"type":"NEW_BUILD","label":"신축 개척파","eligibleRounds":0,"supportingRounds":0,"score":0.0000,"supportPercent":null},
    {"type":"LARGE_COMPLEX","label":"대단지 안정파","eligibleRounds":0,"supportingRounds":0,"score":0.0000,"supportPercent":null},
    {"type":"HIDDEN_VALUE","label":"숨은 가치 발굴파","eligibleRounds":0,"supportingRounds":0,"score":0.0000,"supportPercent":null},
    {"type":"SEOUL","label":"서울 중심파","eligibleRounds":0,"supportingRounds":0,"score":0.0000,"supportPercent":null},
    {"type":"METRO_AREA","label":"수도권 생활권파","eligibleRounds":0,"supportingRounds":0,"score":0.0000,"supportPercent":null}
  ],
  "metrics": [
    {"metric":"LOCATION","eligibleRounds":0,"supportingRounds":0,"minimumRounds":10,"state":"INSUFFICIENT","percent":null},
    {"metric":"NEW_BUILD","eligibleRounds":0,"supportingRounds":0,"minimumRounds":5,"state":"INSUFFICIENT","percent":null},
    {"metric":"LARGE_COMPLEX","eligibleRounds":0,"supportingRounds":0,"minimumRounds":5,"state":"INSUFFICIENT","percent":null},
    {"metric":"VALUE","eligibleRounds":0,"supportingRounds":0,"minimumRounds":5,"state":"INSUFFICIENT","percent":null}
  ]
}
```

## 여섯 유형의 판별 기준

한 판이 여러 유형에 해당하면 각각의 `n`과 `m`에 반영한다. `CROSS_ZONE`과 `WITHIN_ZONE`은 저장된 대진 종류를 사용한다. 입지의 **높은 초기 급지**는 `initialTier` 숫자가 작은 쪽이며, 조회 시점의 `zoneTier`를 사용하지 않는다.

| 코드·이름 | 판별 가능 대진 `n` | 지지 선택 `m` |
|---|---|---|
| `LOCATION` 입지 근본파 | `CROSS_ZONE`, 서로 다른 초기 급지, 높은 초기 급지 단지가 상대보다 5년 이상 오래됐거나 500세대 이상 작거나 대표 거래 ㎡당 가격이 20% 이상 높음 | 높은 초기 급지 단지 선택 |
| `NEW_BUILD` 신축 개척파 | `WITHIN_ZONE`, 양쪽 사용승인 연도 차이 5년 이상 | 더 최근 승인 단지 선택 |
| `LARGE_COMPLEX` 대단지 안정파 | `WITHIN_ZONE`, 양쪽 세대수 차이 500 이상 | 더 세대수가 많은 단지 선택 |
| `HIDDEN_VALUE` 숨은 가치 발굴파 | `WITHIN_ZONE`, 대표 거래 ㎡당 가격 차이 20% 이상 | 더 저렴한 단지 선택 |
| `SEOUL` 서울 중심파 | `CROSS_ZONE`, 한쪽 지역 코드가 `seoul`, 다른 쪽이 `gyeonggi` 또는 `incheon` | 서울 단지 선택 |
| `METRO_AREA` 수도권 생활권파 | 위와 같은 대진 | 경기·인천 단지 선택 |

`m≥1`인 유형 중 점수가 가장 높은 것을 대표로 고른다. 정확히 같은 점수면 지지율 `m/n`, 그다음 판별 가능 판 수 `n`이 높은 유형을 고른다. 모두 같으면 표의 앞쪽 유형을 고른다. `m=0`인 유형은 점수가 높아 보여도 대표 후보에서 제외한다. **여섯 유형 모두 `m=0`이면** 임의의 성향을 붙이지 않는다. 선택 판이 0이거나, 선택은 했으나 어느 유형도 지지하지 않은 경우 모두 여기에 해당할 수 있다.

## 네 지표와 결측 처리

| 지표 | 비교 판과 지지 선택 | 숫자 표시 최소 판 수 |
|---|---|---|
| `LOCATION` 입지 | `CROSS_ZONE`·초기 급지 다름 → 높은 초기 급지 단지 선택 | 10 |
| `NEW_BUILD` 신축 | `WITHIN_ZONE`·승인연도 차이 5년 이상 → 새 단지 선택 | 5 |
| `LARGE_COMPLEX` 대단지 | `WITHIN_ZONE`·세대수 차이 500 이상 → 큰 단지 선택 | 5 |
| `VALUE` 가치 | `WITHIN_ZONE`·㎡당 가격 차이 20% 이상 → 싼 단지 선택 | 5 |

각 지표는 그 지표의 `supportingRounds / eligibleRounds × 100`으로 따로 계산한다. 입지 지표는 입지 근본파보다 조건이 넓다. 높은 급지 쪽에 연식·규모·가격의 불리함이 없어도 초기 급지 차이만 있으면 입지 지표의 비교 판으로 센다.

가격은 저장된 카드의 `representativeSale.priceTenThousandWon / representativeSale.exclusiveAreaSquareMeters`를 비교한다. 차이 비율의 분모는 **저렴한 쪽 ㎡당 가격**이다. 예를 들어 `100/50 = 2.0`과 `240/100 = 2.4`면 `(2.4-2.0)/2.0 = 20%`이므로 포함한다. 반면 `239/100 = 2.39`는 19.5%라 제외한다. 구현은 나눗셈 반올림 없이 양쪽 가격과 면적을 교차 곱해 정확히 비교한다.

- 대표 거래가·면적이 없거나 0 이하이면 **가격이 필요한 유형·지표에서만** 제외한다. 승인연도나 세대수 조건이 성립하면 그 판은 다른 유형에 계속 반영된다.
- 사용승인 연도나 세대수가 0 이하이면 해당 연식·규모 조건에서만 제외한다. 동률이나 차이 미달도 그 조건을 만족하지 않는다.
- 초기 급지가 한쪽이라도 없거나 같으면 입지 근본파·입지 지표에서 제외한다. 지역 유형은 별도로 계산한다.
- 지역 코드가 없거나 `seoul`·`gyeonggi`·`incheon`이 아닌 경우에는 서울/수도권 유형에서만 제외한다.
- 이전 게임의 누락값을 현재 DB 값으로 채우지 않는다. 결측은 해당 계산에서만 제외한다.

## 검증

단위 테스트는 여섯 유형의 복수 해당, 정확히 20% 가격 경계와 ㎡당 가격, 결측·0 값, `m=0` 예외, 점수 동점의 지지율·판수·정의 순서, 네 지표의 5/10판 최소 표본을 확인한다. API 테스트는 쿠키·미완료·개인 응답 캐시 금지를 확인한다. PostgreSQL·PostGIS 통합 테스트는 59→60판, 이전 완료일 복원, 마지막 선택·넘김에서의 저장과 교체, 오래된 결과로 교체되지 않는 조건, 방문자별 결과, OpenAPI 경로를 확인한다.
