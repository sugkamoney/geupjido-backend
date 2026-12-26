# 개발 API 프런트엔드 연동

## 접속 주소와 현재 경계

- 기본 주소: `https://dev-api.geupjido.site`
- API 문서: `https://dev-api.geupjido.site/swagger-ui/index.html`
- OpenAPI JSON: `https://dev-api.geupjido.site/v3/api-docs`
- 헬스 체크: `https://dev-api.geupjido.site/actuator/health`

Swagger UI의 최상위 그룹은 화면 탭 순서대로 **지도 → 월드컵 → 랭킹 → 리포트**다. 월드컵 권역 선택·게임·타임라인·30/60판 결과·내 선택 지도·개인 기록은 월드컵 그룹에 표시한다. 그룹 이름은 문서 탐색용이며 기존 HTTP 경로는 그대로다.

프런트엔드 화면의 실제 연결 상태는 프런트엔드 저장소에서 확인한다. 이 문서는 배포된 백엔드 API의 연동 계약을 설명하며, 화면별 월드컵 연결과 프런트 문의 #217의 답은 [월드컵 IA 화면별 API 연동 안내](worldcup-ia-frontend-handoff.md)에 정리했다. 프런트엔드 담당자가 화면 연결을 맡는다.

지도 연동에서는 권역 목록·검색·상세의 `areaSquareMeters`(㎡)와 권역 상세 단지의 `location`(WGS84 점 또는 `null`)을 사용한다. 위치 없는 단지는 상세 목록에 남지만 핀·단지 검색에서는 제외된다. 생성 OpenAPI의 `MapZone`·`MapComplex`는 지도 응답, `RankingZone`은 랭킹 응답이다. 병합된 `main`의 개발 서버 배포가 성공한 뒤 해당 배포 커밋의 `/v3/api-docs`로 타입을 생성한다. 필드 의미·검색 순서·null 정책은 [지도 탭 조회 API](map-tab-api.md)에 기록했다.

## 로컬 프런트엔드에서 호출

Vite의 `/api` 프록시 대상만 개발 API의 HTTPS 주소로 바꾸고 경로는 그대로 전달한다. 화면에서는 절대 URL 대신 상대 경로를 호출한다. 쿠키가 필요한 요청에는 `credentials: 'include'`를 사용한다.

```ts
// 프런트엔드 담당자에게 전달할 설정 예시
proxy: {
  '/api': { target: 'https://dev-api.geupjido.site', changeOrigin: true },
}

fetch('/api/v1/worldcup/games', {
  method: 'POST',
  credentials: 'include',
});
```

서버는 최초 게임 시작 응답에서 `gjd_uid` 쿠키를 발급한다. 이 쿠키는 `HttpOnly`, `Secure`, `SameSite=Lax`, 경로 `/`이며 JavaScript에서 값을 읽지 않는다. 브라우저가 후속 투표·이어하기 요청에 자동으로 첨부한다. 로컬 페이지에서 API의 절대 HTTPS URL을 직접 `fetch`하면 서로 다른 사이트 간 요청이 되므로 `SameSite=Lax` 쿠키가 후속 `fetch`에 실리지 않는다. Vite 프록시로 브라우저 요청을 같은 출처의 `/api`에 보낸다.

Safari는 HTTP `localhost`에 대한 `Secure` 쿠키 예외를 지원하지 않는다. Safari까지 로컬에서 검증할 때는 신뢰할 수 있는 로컬 HTTPS Vite 주소를 사용하거나, HTTPS로 배포된 동일 사이트의 프런트엔드를 사용한다. 이 조건은 [MDN 쿠키 안내](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/Cookies)에 따른다.

백엔드 CORS는 개발 프런트의 명시적 출처만 허용하고 자격 증명 요청을 허용한다. 새로운 배포 프런트엔드 주소가 확정되면 서버의 허용 출처 설정에 추가한 뒤 사전 요청과 실제 브라우저 쿠키 동작을 검증한다. 와일드카드 출처는 사용하지 않는다.

## 월드컵 요청 순서

화면별 호출 시점·필드·예외 상태는 [월드컵 IA 화면별 API 연동 안내](worldcup-ia-frontend-handoff.md)를 먼저 참조한다. 아래 표는 백엔드 월드컵 경로의 전체 목록이다.

| 순서 | 메서드와 경로 | 용도 |
|---|---|---|
| 1 | `GET /api/v1/worldcup/progress` | 오늘 일반 월드컵 확정 판 수와 30·60판 진행 표시 |
| 2 | `GET /api/v1/worldcup/zones` | 권역 단지 비교를 시작할 수 있는 `zoneId`, `canStart` 조회 |
| 3 | `POST /api/v1/worldcup/games` | 일반 월드컵 10판 시작. 한 게임은 같은 권역 4판과 다른 권역 6판 |
| 4 | `GET /api/v1/worldcup/games/current` | 오늘 일반 월드컵의 최근 게임 재조회 |
| 5 | `PUT /api/v1/worldcup/games/current/rounds/{roundNumber}/vote` 또는 `/skip` | 일반 월드컵 판 확정 |
| 6 | `POST /api/v1/worldcup/zones/{zoneId}/games` | 선택 권역의 단지만으로 비교 10판 시작 |
| 7 | `GET /api/v1/worldcup/zones/{zoneId}/games/current` | 해당 권역 단지 비교의 최근 게임 재조회 |
| 8 | `PUT /api/v1/worldcup/zones/{zoneId}/games/current/rounds/{roundNumber}/vote` 또는 `/skip` | 해당 권역 단지 비교 판 확정 |
| 9 | `GET /api/v1/worldcup/timeline?zoneId={zoneId}` | 최근 선택 20건 조회. `zoneId`를 생략하면 전체 대진 |
| 10 | `GET /api/v1/worldcup/results/30` | 오늘 일반 월드컵 첫 30판의 초기 급지 순서 비교 결과. 30판 완료 후 재조회 가능 |
| 11 | `GET /api/v1/worldcup/results/60` | 오늘 일반 월드컵 1~60판의 성향·4지표 결과. 60판 완료 후 재조회 가능 |
| 12 | `GET /api/v1/worldcup/selections/map` | 첫 선택부터 지난 날짜까지 누적한 내 선택 지도. 30판 전에도 조회 가능 |
| 13 | `GET /api/v1/worldcup/selections/history?page=1&zoneId={zoneId}` | 내 실제 선택 최신 100건을 4건씩 조회. 양쪽 시·구 이름을 포함하며 `zoneId`를 주면 해당 권역의 권역 간 대결을 표시 |

선택 요청 본문은 `{"selectedComplexId":"<현재 판의 left 또는 right complexId>"}`다. 시작 응답은 새 게임이면 201, **같은 흐름의** 기존 게임을 이어가면 200이다. 일반 월드컵과 권역 단지 비교는 각각의 시작·조회·판 확정 경로를 사용한다. 게임 응답의 `matchups`는 고정된 10판이며, `nextRoundNumber`, `selections`, `skips`, `completed`로 진행 상태를 표시한다. 선택·건너뛰기 응답의 `roundResult`에 공개 가능한 좌우 선택 비율이 포함된다. 응답 DTO의 전체 필드는 OpenAPI JSON을 기준으로 확인한다.

새 게임 카드의 `initialTier`는 서비스 초기 편집 급지이며, `zoneTier`는 게임 생성 당시 현재 공개 급지다. 월드컵의 초기 급지 비교 칩에는 `initialTier`를 사용한다. `zoneId`와 `regionCode`도 생성 당시 카드 스냅샷에 포함한다. 이전 형식의 저장 게임에는 이 새 필드가 `null`일 수 있으므로 `zoneTier`를 초기 급지로 대체하지 않는다. 일반 월드컵에서 비슷한 급지 상대를 고르는 기준도 `initialTier`다. 관련 변경은 [#218](https://github.com/sugkamoney/geupjido-backend/issues/218)에서 다룬다.

`progress`는 한국 시간 오늘의 일반 월드컵에서 투표하거나 건너뛴 판만 센다. `completedRounds`, `remainingRounds`, `nextMilestone`, `roundsUntilNextMilestone`을 사용한다. 쿠키가 없어도 0으로 응답하며, 권역 안 단지 비교는 이 수와 일반 월드컵 하루 6게임 한도에 영향을 주지 않는다. 10·20·40·50판은 10판 완료, 30·60판은 개인 결과 진입 시점이다. 현재 게임의 `completed`와 함께 판단해야 새 10판을 시작한 직후 완료 화면이 다시 뜨지 않는다. 경계별 실제 값과 자정 처리 방법은 [월드컵 게임 API의 10판 경계](worldcup-game-api.md#새-월드컵-ia의-10판-경계)를 참조한다. 결과 내용은 [30판 API](worldcup-thirty-round-result.md)와 [60판 API](worldcup-sixty-round-result.md)에서 읽는다. 첫 판부터 열 수 있는 [누적 내 선택 지도](worldcup-selection-map-api.md)는 오늘 진행 수와 별개다.

타임라인은 공개 조회라 쿠키 없이도 호출할 수 있다. 같은 브라우저가 `gjd_uid` 쿠키를 보내면 본인 표에 `mine=true`, `displayName=나`를 돌려준다. 양쪽 단지·권역, 선택 단지 ID, 선택 시각을 사용해 시안의 대결 줄을 그린다. 상세 계약은 [월드컵 타임라인 API](worldcup-timeline-api.md)를 참조한다. 지도 권역의 전체 단지 순위는 `GET /api/v1/map/zones/{zoneId}`를 사용한다.

내 선택 기록은 `gjd_uid`의 일반 월드컵 실제 선택을 반환한다. 전체 목록에는 같은 권역 대진도 포함되며, 지도 권역 필터에는 선택한 권역이 참여한 권역 간 대진만 포함된다. 필터 뒤 최신 100건을 `page=1`부터 4건씩 제공한다. `selectedAt`으로 선택 날짜를 표시하고 양쪽 카드의 `zoneName`과 `cityName`으로 권역·시·구를 표시한다. `consensus`는 조회 시점의 같은 선택 비율이며, 서로 다른 방문자 10명 전에는 `COLLECTING` 상태와 함께 비율·유효표 수가 `null`이다. 상세 필드·빈 페이지·오류 계약은 [개인 선택 기록 API](worldcup-personal-history-api.md)를 참조한다.

2026-11-14 첫 `main` 자동 배포 후 개발 서버의 OpenAPI JSON에 타임라인 경로가 노출되고, 제거한 월드컵 권역 순위 경로는 사라진 것을 확인했다. [배포 검증 기록](dev-auto-deployment.md#첫-자동-배포-확인)

오류 응답은 `code`, `message`를 사용한다. 주요 상태는 잘못된 선택 400, 이어갈 게임 없음 404, 이미 선택한 판 또는 순서 충돌 409, 일반 월드컵 하루 시작 한도 429다. UI는 409를 새 투표 성공으로 처리하지 않고 해당 흐름의 현재 게임을 다시 조회해야 한다.

## 확인한 범위

2026-11-13 개발 서버에서 허용된 로컬 출처의 CORS 사전 요청은 200과 `Access-Control-Allow-Credentials: true`를 반환했고, 허용하지 않은 출처는 403이었다. 익명 쿠키로 게임 시작 201, 첫 판 선택 200, 같은 쿠키로 이어하기 200을 확인했다. 선택은 한 건 저장되고 다음 판 번호는 2였다. 실제 프런트엔드 화면의 브라우저 쿠키 동작은 프런트엔드 API 연결 후 별도로 확인해야 한다.

같은 날 Chrome 브라우저 엔진에서도 로컬 테스트 화면을 임시 `/api` 프록시로 개발 API에 연결해 확인했다. 새 브라우저 프로필에서 게임 생성·첫 판 투표·재조회가 PASS였고, 같은 프로필로 페이지를 다시 열어도 선택 1건과 다음 판 번호 2가 유지됐다. `HttpOnly` 방문자 쿠키는 JavaScript에서 보이지 않았다. 프록시 없이 허용하지 않은 로컬 출처에서 개발 API를 직접 호출한 검사는 브라우저의 `Failed to fetch`로 차단되어 PASS였다. 이는 백엔드 연결 규약 검증이며, 프런트엔드 담당자의 실제 화면 연결 후에는 그 화면에서 다시 확인한다.

## 랭킹 탭 요청과 표시 기준

`GET /api/v1/rankings/zones?region=ALL&tab=GRADE_1&sort=CURRENT`는 공개 조회라 쿠키 없이 호출할 수 있다. `region`은 `ALL`·`SEOUL`·`GYEONGGI_INCHEON`, `tab`은 `GRADE_1`~`GRADE_5`·`COLLECTING`, `sort`는 `CURRENT`·`RISEN`·`FALLEN`이다. 생략하면 차례대로 `ALL`, `GRADE_1`, `CURRENT`가 적용된다. `COLLECTING`에는 `CURRENT` 정렬만 사용할 수 있다.

`gradeCounts`는 선택 지역의 1~5급지별 권역 수이고 `collectingCount`는 민심 급지를 모으는 `INITIAL` 권역 수다. 초기 권역은 현재 급지 탭과 `COLLECTING`에 모두 나타날 수 있으므로 이 수를 합산해 전체 권역 수로 표시하지 않는다. 각 행의 `rankingBasis`가 `INITIAL`이면 초기 급지 기준, `VOTE`이면 발행된 민심 급지 기준이다. `rank`·`rankTotal`은 **선택 지역 전체**에서 매긴 순위와 분모이며, 급지 탭을 바꿔도 해당 지역 내 순위를 다시 매기지 않는다.

`RISEN`·`FALLEN`은 선택 급지 탭 안에서 직전 성공 발행 대비 급지 숫자가 각각 낮아진·높아진 권역만 보여준다. `movement`, `previousTier`, `tierDelta`로 변동을 표시한다. 첫 민심 반영은 초기 급지와 비교하고, 첫 발행 전에는 `movement=NONE`이다. `validVoteCount`·`participantCount`·`crossZoneVoteCount`는 마지막 발행에서 확정된 값으로, 각각 50표·10명·20표 전환 조건의 진행 상황에 사용한다. 권역 행 선택 후 단지 목록과 경계는 `GET /api/v1/map/zones/{zoneId}`에서 조회한다. 전체 필드와 예외 기준은 [랭킹 API 계약](ranking-tab-api.md)을 참조한다.
