# 월드컵 IA 화면별 API 연동 안내

- 관련 작업: [백엔드 #239](https://github.com/sugkamoney/geupjido-backend/issues/239), [프런트 문의 #217](https://github.com/sugkamoney/geupjido-backend/issues/217)
- 대조 자료: [프런트 디자인 QA 2026-12-06](https://github.com/sugkamoney/geupjido-frontend/blob/docs/design-qa/docs/product/design-qa/2026-12-06-design-qa.md) W1·W2, [현행 기획](https://app.notion.com/p/3cd9bfb122db80ada91cda2517198628)의 12월 6일 월드컵 IA
- 확인 기준: 2026-12-12 `main` 커밋 `ea9841e`의 [개발 서버 배포](https://github.com/sugkamoney/geupjido-backend/actions/runs/48942853235). 개발 서버 [Swagger UI](https://dev-api.geupjido.site/swagger-ui/index.html)와 [OpenAPI JSON](https://dev-api.geupjido.site/v3/api-docs)에 아래 경로가 등록돼 있다.

이 문서는 **현재 배포된 백엔드 응답을 화면에 연결하는 계약**이다. #217과 디자인 QA는 당시 30판 ‘내 선택 리포트’를 전제로 작성됐고, 이후 확정된 IA는 월드컵 안의 ‘리포트’ 명칭과 30판 공유를 제거했다. 디자인 QA의 W1·W2에 적힌 `BE 필요`는 조사 당시의 상태이며 지금은 해당 조회 API가 배포됐다. 화면 문구와 집계 범위를 현재 계약에 맞춰야 한다. 아래 JSON 수치는 **설명용 가상 예시**이며 개발 DB의 실제 투표 수가 아니다.

## 화면에서 부르는 순서

```mermaid
flowchart TD
    A[월드컵 열기] --> B[오늘 진행 GET /progress]
    A --> C[현재 10판 GET /games/current]
    C -->|404 · 게임 없음| D[시작 버튼 POST /games]
    C -->|completed=false| E[저장된 판 표시]
    C -->|completed=true| G[현재 게임 응답과 GET /progress]
    D --> E
    E --> F[선택 PUT /vote 또는 넘김 PUT /skip]
    F --> G[현재 게임 응답과 GET /progress]
    G -->|10·20·40·50판| H[10판 종료 화면]
    G -->|30판| I[GET /results/30]
    G -->|60판| J[GET /results/60]
    G -->|진행 중| E
    H -->|10판 더| D
    I -->|10판 더| D
    A --> K[GET /selections/map · 1판부터 열기]
    K --> L[권역 선택 GET /selections/history?zoneId=...]
```

시작 버튼은 사용자가 실제로 시작할 때 누른다. 조회만으로 새 게임이나 쿠키를 만들지 않는다. `GET /games/current`의 404는 해당 흐름에서 이을 게임이 없다는 뜻이다. 결과 화면 여부는 **최근 게임의 `completed`와 오늘 `progress.completedRounds`를 함께** 판단한다. 예를 들어 30판째 선택·넘김 직후 `completedRounds=30`, `nextMilestone=60`이어도 30판 결과를 열 수 있다. `nextMilestone`은 *앞으로* 도달할 이정표다. 상세 경계는 [게임 API](worldcup-game-api.md#새-월드컵-ia의-10판-경계)에 있다.

| 화면·영역 | 호출과 필요한 필드 | 표시·분기 |
|---|---|---|
| 일반 월드컵 진입·판 사다리 | `GET /api/v1/worldcup/progress`: `completedRounds`, `remainingRounds`, `nextMilestone`, `roundsUntilNextMilestone`; `GET /api/v1/worldcup/games/current`: `matchups`, `selections`, `skips`, `nextRoundNumber`, `completed` | `selections[].roundNumber`와 `skips[].roundNumber`로 이번 10판 칸을 채운다. `selections[].selectedComplexId`를 같은 `roundNumber`의 카드에 연결해 ‘고른 곳’을 표시한다. |
| 게임 시작·대진 카드 | `POST /api/v1/worldcup/games` → `matchups[].left/right`; `matchups[].roundNumber`·`type` | 새 게임 201, 진행 중인 게임 이어가기 200. 카드의 `complexId`를 선택 요청에 사용한다. 일반 게임은 다른 권역 6판·같은 권역 4판이다. |
| 한 판 선택·넘김·고른 뒤 비율 | `PUT /api/v1/worldcup/games/current/rounds/{roundNumber}/vote`에 `selectedComplexId`; 또는 `/skip`; 응답 `roundResult` | 선택한 판의 `roundResult.available=true`일 때만 `leftPercent/rightPercent`를 표시한다. `false`면 둘 다 `null`이다. 비율을 보여주는 시간과 다음 판 전환은 화면 동작이다. |
| 10·20·40·50판 종료 | 위 판 확정 응답의 `completed=true`와 `GET /progress` | 10판 결과 API는 없다. 이번 10판에서 고른 곳은 현재 게임의 `selections`와 `matchups`로 표시한다. |
| 30판 결과·다시 보기 | `GET /api/v1/worldcup/results/30` | 오늘 1~30판의 **초기 급지 순서와의 일치**다. `selectedRounds`, `skippedRounds`, `comparableRounds`, `alignedRounds`, `differentRounds`, `state`, `tendency`, `alignedPercent`, `headline`을 사용한다. 30판 완료 뒤 같은 날 재조회할 수 있다. |
| 60판 성향·이미지 | `GET /api/v1/worldcup/results/60` | 오늘 1~60판의 `representativeType`, `representativeLabel`, `strength`, 여섯 `types[]`, 네 `metrics[]`를 사용한다. `shareImageAvailable=false`면 성향 이미지 저장을 숨긴다. 링크 복사는 공유자 비교가 없는 일반 월드컵 시작 URL이다. |
| 내 기록 요약 | `GET /api/v1/worldcup/me` | 익명 이름·번호, 누적 비교 판 수, 오늘 완료·남은 판 수, 다음 반영 시각, 마지막 60판 완료 날짜를 받는다. 결과 날짜로 버튼 상태를 표시하고 열 때 상세를 조회한다. [내 기록 API 계약](worldcup-my-record-api.md) |
| 내 기록의 마지막 60판 결과 | `GET /api/v1/worldcup/results/60/latest` | 60판 결과와 같은 응답에서 `date`로 완료 날짜를 표시한다. 새날 60판을 완료할 때 결과가 교체된다. HTTP 404 `RESULT_NOT_FOUND`는 완료 이력이 없는 상태로 처리한다. |
| 내 선택 지도 | `GET /api/v1/worldcup/selections/map`: `zones[]`의 `zoneId`, `comparisonCount`, `selectionCount`, `selectionRatePercent`, `band`, `hasSelection` | **1판부터** 열 수 있다. 권역 간 실제 선택이 아직 없으면 모든 권역이 0회다. 지난 날짜를 포함한 누적 권역 간 선택이며, 경계·이름은 기존 지도 API의 같은 `zoneId`로 연결한다. |
| 지도 권역 선택·개인 기록 | `GET /api/v1/worldcup/selections/history?page=1&zoneId={zoneId}` | 선택 권역이 참여한 **다른 권역과의 대진**을 최신순 4건씩 표시한다. `selectedComplexId`로 선택한 카드, `selectedAt`으로 날짜, 양쪽 카드의 `zoneName`·`cityName`으로 권역과 시·구를 표시한다. 전체 목록은 `zoneId`를 생략한다. |
| 권역 상세 ‘단지 비교’ | `POST /api/v1/worldcup/zones/{zoneId}/games`, 같은 경로의 `/current`와 판 확정 | `ZONE_COMPLEX`는 별도 진행 흐름이다. 일반 월드컵 하루 60판·30/60판 결과·내 선택 지도·개인 기록에 넣지 않는다. |
| 공개 월드컵 타임라인 | `GET /api/v1/worldcup/timeline?zoneId=...` | 최근 **전체 방문자** 선택 최대 20건이다. 개인 기록 API 대신 사용하지 않는다. |

`/api/v1/worldcup` 접두어를 생략해 적은 표의 `/progress`, `/games/current`, `/results/*`, `/selections/*`는 모두 이 접두어 뒤에 붙인다. 요청·응답의 전체 필드는 각 [게임](worldcup-game-api.md), [30판](worldcup-thirty-round-result.md), [60판](worldcup-sixty-round-result.md), [지도](worldcup-selection-map-api.md), [개인 기록](worldcup-personal-history-api.md) 계약에서 확인한다.

## #217 질문별 답

| #217 질문·시안 표시 | 현재 답과 연결 방법 |
|---|---|
| “오늘 30판 중 23판 선택” | `results/30.selectedRounds=23`, `skippedRounds=7`, `resultRounds=30`으로 표시 가능하다. 선택과 넘김은 모두 30판 도달 수에 들어간다. |
| “사람들과 같은 선택 12판” | **30판 결과 API의 집계값이 아니다.** 현행 30판 결과는 다른 권역·서로 다른 초기 급지의 대진에서 높은 초기 급지 쪽을 골랐는지를 센다. `alignedRounds`를 ‘사람들과 같은 선택’으로 표기하면 뜻이 틀린다. 현행 화면에서는 이 문구를 제거하고 ‘급지 순서와 같게/다르게’를 사용한다. |
| “이번 30판에서 처음 고른 권역 3곳” | 현재 30판 결과와 개인 기록 API에 이 지표·목록은 없다. 현행 30판 핵심 결과에도 포함하지 않는다. 필요하다는 새 기획 결정이 나오면 ‘처음’의 전체 기록 기준과 별도 API를 정한다. 최근 100건 기록만으로 전체 기간의 첫 선택을 단정할 수 없다. |
| “권역 10판 중 7판 선택 · 선택률 70%” | 지도 API는 해당 권역의 **전체 기간 권역 간 비교** `comparisonCount`와 `selectionCount`, 누적 `selectionRatePercent`를 제공한다. 10판·오늘만의 수치라고 쓰면 안 된다. 권역의 목록은 `history?zoneId=`로 조회한다. 그 목록은 최근 100건 제한이 있으므로 지도 누적 수치를 목록 길이로 다시 계산하지 않는다. |
| 대진별 “같은 선택 68% · 770명” | 개인 기록의 `consensus.selectedPercent`는 **내가 고른 쪽**의 현재 유효표 비율이다. `validVoteCount`는 서로 다른 인원수가 아니라 유효 **표** 수라 ‘770표’로 써야 한다. 단지 쌍에 서로 다른 익명 방문자 10명 미만이면 `state=COLLECTING`, 비율·표 수 모두 `null`이며 ‘선택이 모이는 중’으로 표시한다. |
| 누적 지도와 색 구간 | 지도 API가 모든 서비스 권역의 `band`를 반환한다. `NO_COMPARISON`, `LOW_SAMPLE`(1~4판), 5판 이상 `BELOW_30`·`FROM_30_TO_BELOW_70`·`AT_LEAST_70`이다. 화면은 받은 `band`로 색을 칠한다. 선택률 정수 반올림과 색 경계 판단이 다른 경우도 서버 값이 기준이다. |
| 30판·60판 공개 시점 | 오늘 일반 월드컵 확정 30판부터 `results/30`, 60판부터 `results/60`이 200이다. 완료 전 409 `RESULT_NOT_READY`, 유효한 쿠키·오늘 기록이 없으면 404 `RESULT_NOT_FOUND`다. 30판은 60판 진행 중에도 같은 날 다시 열 수 있다. 60판 결과는 31~60판만이 아닌 **1~60판 전체**다. 한국 시간 자정 뒤에는 오늘 범위가 새로 시작된다. |
| “누적 선택 지도 열기” | 위 지도 API와 같은 데이터다. 30판 잠금이 없어 1판부터 열 수 있다. 아직 권역 간 선택이 없으면 전체 권역이 0회 상태다. |
| 고른 카드의 “⌂ 배치표 2.6” | 저장된 카드 `initialTier`가 **서비스 초기 급지**다. 원본 배치표만의 값이 아니므로 화면 문구는 ‘초기 급지’로 쓴다. `zoneTier`는 게임 생성 당시 현재 공개 급지이며 이후 민심 급지로 달라질 수 있다. 이전 게임의 `initialTier=null`을 `zoneTier`로 대체하지 않는다. |

**서로 다른 세 비율:** 30판 `alignedPercent`는 *초기 급지 순서와 내 선택*, 지도 `selectionRatePercent`는 *해당 권역이 나왔을 때 내가 그 권역을 고른 누적 비율*, 기록 `consensus.selectedPercent`는 *같은 두 단지 중 내가 골랐던 쪽의 현재 전체 유효표 비율*이다. 화면에서 이 숫자들을 서로 바꿔 쓰지 않는다.

## 실제 필드 형태와 화면 상태

아래 예시는 필드 이름과 상태 분기를 보여주는 **가상 응답**이다. URL의 `zone-a`와 단지 ID는 실제 서비스 식별자가 아니다.

### 진행·판 확정

30판을 마친 직후 `GET /api/v1/worldcup/progress`의 예시다. 이때 30판 결과 버튼은 `completedRounds >= 30`으로 연다.

```json
{
  "date": "2026-12-12",
  "dailyLimit": 60,
  "completedRounds": 30,
  "remainingRounds": 30,
  "nextMilestone": 60,
  "roundsUntilNextMilestone": 30
}
```

한 판 선택 요청은 다음과 같다. 응답은 게임의 `matchups` 10개와 현재 `selections`·`skips`, `nextRoundNumber`·`completed`, 그리고 방금 판의 `roundResult`를 포함한다. 응답 전체의 예시는 [게임 API 문서](worldcup-game-api.md)에 있다.

```http
PUT /api/v1/worldcup/games/current/rounds/1/vote
Content-Type: application/json

{"selectedComplexId":"complex-a"}
```

위의 `complex-a`는 가상 ID이며 실제 요청에는 현재 판의 `left.complexId` 또는 `right.complexId`를 넣는다. `roundResult.available=false`이면 `leftPercent`와 `rightPercent`가 `null`이다. 이는 요청 실패가 아니라 공개 표본이 부족한 상태다. 건너뛰기는 같은 판의 `/skip`으로 본문 없이 보내며 게임 진행 수에는 1판으로 들어간다.

### 30판 결과

첫 30판에서 10판을 고르고 그 10판이 모두 비교 가능했으며, 높은 초기 급지 쪽을 7판 고른 예시다. 20판은 넘겼다.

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

`state=READY`는 비교 가능 판이 10판 이상인 경우다. 1~9판은 `INSUFFICIENT`, 모두 넘김은 `ALL_SKIPPED`, 골랐지만 비교할 판이 없으면 `NO_COMPARABLE`이다. 뒤 세 상태의 `tendency`·`alignedPercent`는 `null`이므로 비율 막대를 숨긴다. `alignedRounds`는 사람들의 다수 의견과 무관하다.

### 60판 결과

60판을 모두 넘긴 경우의 핵심 상태다. 실제 응답은 `types` 여섯 건과 `metrics` 네 건을 **항상** 함께 반환한다. 각 요소의 필드와 전체 JSON은 [60판 결과 계약](worldcup-sixty-round-result.md#응답-계약)에 있다.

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

여섯 유형의 `supportingRounds`가 모두 0일 때만 대표 유형을 억지로 붙이지 않는다. 지표별 `state=INSUFFICIENT`는 `percent=null`로 ‘— · 비교 판 부족’을 표시한다. 유형이 있을 때는 `representativeLabel`이 성향 카드 제목이고 `strength=CLEAR/EARLY`는 표현 강도다. `shareImageAvailable`은 **화면의 이미지 저장 가능 여부**이며 서버가 이미지 파일을 만드는 API는 아니다. 친구에게 같은 대진을 보여주는 비교 흐름은 이번 IA에서 제외한다.

### 내 선택 지도·권역별 기록

지도 응답은 모든 서비스 권역을 포함한다. 아래는 **두 권역만 발췌**한 형태다. 실제 지도 도형·권역 이름은 기존 지도 API의 `zoneId`로 결합한다.

```json
{
  "zones": [
    {"zoneId":"zone-a","comparisonCount":1,"selectionCount":1,"selectionRatePercent":100,"band":"LOW_SAMPLE","hasSelection":true},
    {"zoneId":"zone-b","comparisonCount":1,"selectionCount":0,"selectionRatePercent":0,"band":"LOW_SAMPLE","hasSelection":false}
  ]
}
```

지도에서 `zone-a`를 누르면 `GET /api/v1/worldcup/selections/history?page=1&zoneId=zone-a`를 부른다. `page`는 **1부터**, `pageSize`는 4다. 아래 `consensus`의 82%·11표는 조회 당시 전체 단지 쌍에서 방문자 10명 이상이 만든 유효표를 가정한 값이다.

```json
{
  "page": 1,
  "pageSize": 4,
  "totalCount": 1,
  "totalPages": 1,
  "items": [
    {
      "selectedAt": "2026-12-11T03:00:00Z",
      "matchType": "CROSS_ZONE",
      "left": {"complexId":"complex-a","name":"왼쪽 단지","zoneId":"zone-a","zoneName":"왼쪽 권역","cityName":"강남구"},
      "right": {"complexId":"complex-b","name":"오른쪽 단지","zoneId":"zone-b","zoneName":"오른쪽 권역","cityName":"분당구"},
      "selectedComplexId": "complex-a",
      "consensus": {"state":"VISIBLE","selectedPercent":82,"validVoteCount":11}
    }
  ]
}
```

10명 전에는 `consensus={"state":"COLLECTING","selectedPercent":null,"validVoteCount":null}`이다. 비교 기록 화면은 `selectedAt`으로 선택 날짜를 표시하고, 카드의 `zoneName`과 `cityName`을 함께 사용한다. 예전 카드의 시·구 이름은 투표 때 저장한 권역을 통해 채운다. 전체 목록에는 같은 권역 대진도 포함되며, `zoneId` 필터에는 권역 간 대진만 들어간다. 필터를 먼저 적용한 뒤 최신 100건을 사용하므로 `totalCount`는 최대 100이다. 지도의 누적 비교 횟수는 `comparisonCount`에서 읽는다.

## 쿠키·오류·날짜 처리

프런트는 같은 출처의 `/api` 프록시를 사용하고 쿠키가 필요한 `fetch`에 `credentials: 'include'`를 넣는다. 서버는 첫 `POST /games`에서 `gjd_uid`를 `HttpOnly`·`SameSite=Lax` 쿠키로 발급한다. JavaScript에서 쿠키 값을 읽어 요청 본문에 넣지 않는다. [개발 API 프런트 연동](dev-api-frontend-handoff.md#로컬-프런트엔드에서-호출)에 프록시 예시가 있다.

| 상황 | 응답·화면 처리 |
|---|---|
| 쿠키 없이 진행 조회 | `GET /progress` 200, 오늘 확정 0판. 새 쿠키 발급 없음 |
| 쿠키 없이 현재 게임 조회 | `GET /games/current` 404 `GAME_NOT_FOUND`. 시작 버튼을 누른 뒤 `POST /games` |
| 쿠키 없이 내 선택 지도·기록 조회 | 각각 200. 지도는 모든 권역 0회, 기록은 `items: []`. 조회로 쿠키를 만들지 않음 |
| 30·60판 결과를 아직 채우지 못함 | 각각 409 `RESULT_NOT_READY`. 현재 판을 이어간다 |
| 결과에 쓸 유효한 쿠키·오늘 게임이 없음 | 각각 404 `RESULT_NOT_FOUND`. 지난 날짜 결과를 오늘 API에서 찾지 않음 |
| 같은 판을 다른 후보로 바꾸거나 순서가 어긋남 | 판 확정 409. 현재 게임을 다시 조회하고 저장된 선택·넘김 상태를 반영 |
| 일반 월드컵 새 게임을 오늘 6개 시작함 | 추가 시작 429 `DAILY_GAME_LIMIT_REACHED`. 권역 단지 비교는 이 한도 밖 |
| 기록 `page < 1` 또는 빈 `zoneId` | 400 `INVALID_REQUEST`. 존재하지만 기록이 없는 권역은 200과 빈 페이지 |

오류 본문은 `{"code":"RESULT_NOT_READY","message":"..."}`처럼 `code`와 `message`다. 분기에는 `code`를 쓰고 문구를 고정해야 한다면 프런트의 현재 화면 문구를 사용한다. 개인정보가 포함된 조회 응답은 `Cache-Control: no-store`다. `Asia/Seoul` 자정에 일반 월드컵 오늘 진행·30/60판 결과의 날짜가 바뀐다. 반면 내 선택 지도·개인 기록은 이전 날짜까지 계속 남는다. 권역 단지 비교의 현재 게임은 별도 흐름이며 날짜가 바뀌어도 이어갈 수 있다.

## 프런트 전달 시 확정할 표현

- 월드컵 안의 이름은 **30판 결과 / 60판 결과 / 내 선택 지도**로 구분한다. 레일의 **주간 리포트**와 섞지 않는다.
- `initialTier`는 ‘초기 급지’, `zoneTier`는 카드 생성 당시 ‘현재 공개 급지’다. ‘배치표 1.1 원본 급지’라고 쓰지 않는다.
- 단지 쌍의 전체 선택 수는 `validVoteCount` **표**이고 익명 방문자 수가 아니다. 사람 수가 필요한 별도 화면 지표는 현재 계약에 없다.
- 지도·랭킹의 현재 공개 급지는 권역 유효표 50표·방문자 10명·권역 간 유효표 20표가 모두 모이면 다음 3시간 정기 집계에서 자동 전환한다. 한 번 투표할 때마다 즉시 바뀌지 않는다. 월드컵 30/60판 분석에는 대진 당시 `initialTier`를 쓴다.
- 60판 성향 이미지는 프런트가 결과 필드로 구성한다. 일반 시작 링크의 실제 URL 경로는 프런트 라우터에서 정하며, 링크에는 개인 결과나 친구 비교 데이터를 넣지 않는다. 30판 공유·친구 동일 대진 비교·‘나의 논쟁픽’은 이번 범위 밖이다.

## 검증 범위

2026-12-12 개발 서버 OpenAPI에서 당시 월드컵 경로와 응답 스키마 필드를 확인했다. 당시 비교 기록은 한 페이지에 3건을 반환했다. 페이지 크기와 시·구 이름의 최신 계약은 [개인 선택 기록 API](worldcup-personal-history-api.md)를 참고한다. 예시의 유효 선택·30/60판 결과는 **가상 시나리오**다. [IA-09 백엔드 검증](../history/2026-12-12-worldcup-ia-backend-verification.md)은 로컬 PostGIS와 격리 DB의 HTTP 투표·발행을 확인했다. 프런트 실제 화면 연결의 브라우저 검증은 프런트 연동 뒤 별도로 남는다.
