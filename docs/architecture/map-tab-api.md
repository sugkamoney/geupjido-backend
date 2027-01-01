# 지도 탭 조회 API

관련 이슈: [#154](https://github.com/sugkamoney/geupjido-backend/issues/154), [#157](https://github.com/sugkamoney/geupjido-backend/issues/157)

새 조회 경로는 Swagger의 **지도** 태그 아래에 묶는다. 요청과 응답은 JSON이며 조회 결과에 `Cache-Control: no-store`를 붙인다. 기존 월드컵 게임 생성·선택·건너뛰기 경로는 그대로 사용한다.

| 요청 | 용도 |
|---|---|
| `GET /api/v1/map/cities` | 구·시 라벨, 중심 좌표, 화면 맞춤용 경계 상자와 초기·민심 급지 평균 |
| `GET /api/v1/map/zones?west=&south=&east=&north=` | 화면 경계와 겹치는 권역의 라벨·급지·단지 수·발행된 유효표 수 |
| `GET /api/v1/map/complexes?west=&south=&east=&north=` | 화면 안 단지 핀. 투표 후보 여부와 무관하게 서비스 단지 전부 조회 |
| `GET /api/v1/map/zones/{zoneId}` | 선택한 권역의 지도 표시용 GeoJSON 경계와 전체 단지 목록 |
| `GET /api/v1/map/search?q=` | 구 최대 3, 권역 최대 5, 단지 최대 6건 검색 |
| `GET /api/v1/map/status` | 발행 시점의 참여·유효표·전환 권역 수와 다음 예약 집계 시각 |

지도 탭의 화면 요소와 백엔드 연결은 다음과 같다.

| 화면 요소 | 데이터 또는 요청 |
|---|---|
| 구·시 라벨과 마우스 카드 | `/map/cities`의 위치·경계 상자·급지 평균·평균에 포함된 권역 수 |
| 권역 라벨과 마우스 카드 | `/map/zones`의 위치·초기/민심 급지·각 전체 순위와 대상 수 |
| 단지 핀 | `/map/complexes`의 단지 ID·권역 ID·좌표·이름·세대수 |
| 선택한 권역 면·머리글·급지 카드·단지 목록 | `/map/zones/{zoneId}`의 GeoJSON·광역 지역명·구/시 이름·권역 순위·전체 단지 |
| 검색 결과 | `/map/search`의 구·권역·단지 목록. 각 결과에 선택 후 이동할 ID와 위치가 있다 |
| 상태 카드·펼친 칸 | `/map/status`의 참여·유효표·급지별 권역 수·발행·예약 시각 |
| 지도 투표함의 랜덤 시작 | 기존 `POST /api/v1/worldcup/games` |
| 선택한 권역의 단지 비교 | 기존 `GET /api/v1/worldcup/zones`의 `canStart` 확인 후 `POST /api/v1/worldcup/zones/{zoneId}/games`. 시작 불가 권역은 기존 `GET /api/v1/worldcup/zones/{zoneId}/alternatives`로 대체 권역 조회 |

줌 단계에 따른 표시, 경계·라벨·핀의 선택·겹침·애니메이션, 검색창 키보드 조작은 프런트엔드가 위 데이터를 사용해 처리한다. 일반 월드컵과 권역 단지 비교는 진행 상태를 따로 보관한다. 같은 권역에 미완료 단지 비교가 있으면 그 권역의 게임을 이어간다.

좌표는 WGS84 경도·위도(`longitude`, `latitude`)이다. 지도 범위 매개변수도 같은 좌표계이며 `west < east`, `south < north`를 요구한다. 권역 목록에는 중심과 실제 경계 면적만 포함하고, 큰 GeoJSON 경계는 권역을 선택할 때 조회한다. 구·시 응답의 `bounds`는 해당 행정구역의 지도 확대 범위다. 검색은 공백과 영문 대소문자를 무시해 이름에 검색어가 포함되는지 확인한다. 없는 권역은 `ZONE_NOT_FOUND` 404, 잘못된 범위·검색어는 `INVALID_REQUEST` 400을 반환한다.

## 프런트 지도 이동·라벨 배치 계약

- 권역 공통 응답 `MapZone`의 `areaSquareMeters`는 원본 `zone.polygon`의 면적을 **㎡**로 계산한 양수다. PostGIS geography가 다중 면을 합하고 내부 링(hole)을 제외한다. 목록·검색·상세는 같은 값을 반환한다. 권역과 지도 범위의 교차 판정, 단지 소속 판정에도 원본 `zone.polygon`을 사용한다.
- 권역 상세 `complexes[]`의 `location`은 기존 단지 핀·단지 검색의 위치와 같은 DB `complex.location`에서 읽은 WGS84 점이다. 위치가 없으면 필드 자체를 유지하고 `null`로 반환한다. 핀과 단지 검색은 위치가 없는 단지를 조회하지 않는다. 상세에는 위치·가격·투표 후보 여부와 관계없이 해당 권역의 모든 단지를 유지한다.
- 권역 상세의 `polygon`은 지도에서 칠할 면을 나타내는 WGS84 GeoJSON **MultiPolygon** 객체다. 공식 한강 수면을 적용한 권역은 `zone.display_polygon`을 반환한다. 표시 경계를 저장하지 않은 권역은 원본 `zone.polygon`을 반환한다. `coordinates`에는 모든 면과 내부 링을 포함한다.
- 지도 검색어 `q`는 공백을 포함해 1~80자이며 공백만 입력할 수 없다. 구·권역 검색은 이름에서 일치가 시작되는 위치가 빠를수록, 같으면 짧은 이름과 이름·ID 순으로 정렬한다. 단지 검색도 일치 위치·공백 제거 이름 길이·이름·ID 순이다. 프런트는 검색 결과의 서버 순서를 사용한다.
- 생성 OpenAPI의 지도 권역은 `MapZone`, 지도 상세 단지는 `MapComplex`, 랭킹 권역은 `RankingZone`으로 구분한다. 응답 필드는 항상 존재하며 값이 없을 수 있는 필드만 `null`을 허용한다. 지도 상세의 `zoneRank`·`score`·`price`·`priceSource`·`representativeArea`·`lastDealDate`·`approvalDate`·`location`, 권역의 `initialTier`·`voteTier`·`initialRank`·`voteRank`가 해당한다. 지도 `400`과 상세 `404`는 `{code,message}` 응답을 사용한다.
- 이 변경은 기존 GET 경로와 필드 의미·목록 정렬을 유지한 필드 추가다. 프런트는 병합·개발 서버 배포가 완료된 `main` 커밋의 `/v3/api-docs`를 고정해 타입을 생성해야 한다. PR 브랜치의 명세나 배포 전 `/v3/api-docs`를 새 계약으로 취급하지 않는다.

실제 HTTP 응답 확인에는 `python3 -B scripts/test/map-api-contract-smoke.py http://127.0.0.1:18080`을 사용한다. 이 검증은 전체 서비스 권역의 단지 수와 실제 지도 핀 수를 먼저 비교해 좌표 누락을 감지한다. 이어 권역 목록·검색·상세의 면적, 상세·핀·검색의 단지 좌표, GeoJSON, 생성 OpenAPI와 400·404 오류를 읽기 요청만으로 대조한다. 로컬에서 Redis를 실행하지 않아 종합 health가 `DOWN`이어도 지도 조회를 검증할 수 있도록 애플리케이션 liveness를 확인한다. 위치가 없는 단지의 `location:null`은 로컬 PostGIS 통합 테스트에서 거래·순위·목록 순서를 유지한 채 검증한다.

## 공식 한강 수면 적용

`V34` 마이그레이션은 `zone.display_polygon`을 추가한다. `scripts/location/apply_han_river_display_boundary.py`에 공식 한강 수면 파일과 검토한 권역 ID를 넘기면 PostGIS가 여러 수면 도형을 하나로 합쳐 원본 권역에서 교차 영역을 뺀다. 결과는 응답의 경위도 소수점 6자리와 같은 정밀도로 정리하고 유효한 MultiPolygon으로 저장한다. 원본 경계가 바뀌면 표시 경계를 비우므로, 새 원본을 확인한 뒤 같은 절차로 다시 적용한다.

입력 파일은 환경공간정보서비스 세분류 토지피복 `lv3_2025y`의 하천(`l3_code=711`) 중 대상 권역의 한강 수면만 담은 WGS84 GeoJSON `FeatureCollection`이다. 권역과 겹치는 하천 도형을 빠짐없이 확인하고 `properties.l3_code`를 보존한다. 원본 SHP의 좌표계가 다르면 WGS84로 변환한 RFC 7946 GeoJSON을 사용한다. [공식 레이어](https://aid.mcee.go.kr/api/land.do) · [토지피복 분류 기준](https://aid.mcee.go.kr/intro/land.do)

마이그레이션이 적용된 로컬 DB에서 우선 롤백 모드로 실행한다.

```bash
python3 -B scripts/location/apply_han_river_display_boundary.py \
  --water-geojson data/location/boundary/official-han-river-apgujeong-2025.geojson \
  --zone-id gangnam-apgujeong \
  --container geupjido-postgres --db-user postgres --database geupjido
```

출력의 `official_water_square_meters`는 원본 권역과 공식 수면이 겹친 면적이다. `polygon_count`와 `hole_count`는 결과의 면과 내부 링 수다. `pins_outside_after`는 원래 권역 안에 있었다가 표시 경계 밖이 되는 단지 핀 수다. 이 값과 대조 좌표를 검토한 뒤 `--apply`를 붙이면 저장한다. 여러 권역을 적용할 때는 공식 데이터가 해당 구간을 모두 포함하는지 확인하고 `--zone-id`를 권역마다 지정한다. 컨테이너 밖의 `psql`을 사용한다면 `--container`를 빼고 표준 PostgreSQL 접속 설정을 사용한다.

적용 파일은 Git에서 제외한다. 새 환경에서 화면에 반영하려면 마이그레이션과 함께 해당 환경 DB에 검토한 파일을 적재한다. 압구정·옥수의 최신 적용 방법은 [시범 권역 경계 보완 기록](../history/2026-12-30-han-river-pilot-remaining-water.md), 다른 강변 38권역은 [공식 한강 수면 적용 확대 기록](../history/2026-12-28-han-river-display-expansion.md)을 참고한다.

## 급지와 단지 순위

- `initialTier`는 **현재 서비스 DB의 초기 편집 급지**다. 배치표 원문값과 그 밖의 권역에 추정해 배정한 값을 모두 포함한다. 따라서 이 필드를 배치표 1.1의 원본값이라고 표시하면 안 된다.
- `voteTier`는 `rankingBasis=VOTE`가 된 권역에서만 값이 있다. 그 전에는 `null`로 주어 민심 기준 화면에서 `모으는 중`을 표시할 수 있게 한다. `rankingBasis`는 `INITIAL` 또는 `VOTE`다.
- 구·시의 `initialTier`는 해당 권역 초기 급지 평균을 소수 첫째 자리로 내린 값이고, `voteTier`는 투표 급지가 발행된 권역만 평균한 값이다. 투표 급지가 없으면 `null`이다. `initialTierZoneCount`와 `voteTierZoneCount`는 각 평균에 포함된 권역 수다.
- 권역의 `initialRank`/`initialRankTotal`은 초기 급지가 있는 전체 서비스 권역끼리 비교한 순위와 대상 수다. `voteRank`/`voteRankTotal`은 투표 급지가 발행된 권역끼리 비교한 값이다. 해당 급지가 없으면 순위는 `null`이다. 동률은 초기 급지에서 권역 이름·ID, 민심 급지에서 원점수·유효표 수·권역 이름·ID 순으로 풀어 공동 순위를 만들지 않는다. 화면 범위만이 아니라 전체 활성 서비스 권역에서 순위를 계산한다.
- 권역 상세의 `complexes`에는 서비스 범위의 모든 단지를 포함한다. `INITIAL`일 때 `zoneRank`는 대표 거래 가격을 면적으로 보정해 계산한 잠정 순위다. `VOTE`일 때 활성 투표 후보만 투표 순위를 가지며, 비활성 단지의 순위와 점수는 `null`이다. `voteCandidate`가 후보 여부를 나타낸다.
- 권역 상세 단지 목록은 `zoneRank` 오름차순으로 제공한다. 전환 전에는 **㎡당 대표 가격**, 전환 후에는 **투표 점수**로 매긴 순위다. 시안의 단순 거래 총액 내림차순 및 `최근 거래가`라는 문구는 이 API의 순위·가격 의미와 다르다. 화면은 `대표 거래가`와 현재 `rankingBasis`에 맞는 순위 안내를 사용한다. 순위가 없는 단지는 목록 뒤에 남으며, 투표 전환 후 비활성 후보의 순위는 비운다.
- `price`, `representativeArea`, `lastDealDate`는 **선택된 대표 거래**의 값이다. 가장 최근 체결된 거래라는 뜻은 아니므로 화면 문구에서도 `최근 거래가`로 단정하지 않는다.
- `priceSource`의 `APARTMENT_SALE`은 일반 아파트 매매를, `PRESALE_OR_OCCUPANCY_RIGHT`는 검증된 분양권·입주권 전매에 근거한 임시 가격을 뜻한다. 권리 거래 가격은 화면에서 `분양권·입주권 거래 기준`으로 표시한다. 대표 거래를 고르지 못한 단지는 가격·계약일·전용면적·가격 출처 모두 `null`이다.
- 지도 상세의 `이 권역 단지 비교하기`는 [권역 안 단지 비교](worldcup-game-api.md)를 시작한다. 대진 10판 모두 선택 권역의 서로 다른 단지끼리 비교한다. 월드컵 배너의 일반 게임은 별도로 같은 권역 4판과 비슷한 급지의 다른 권역 6판을 만든다.

## 상태 카드의 시점

상태 카드의 `validVoteCount`, `participantCount`와 권역의 `validVoteCount`는 마지막 3시간 집계에서 확정한 유효표 스냅샷이다. 선택 직후의 실시간 표 수가 아니다. 중복 표 제외와 권역 간 표의 양쪽 권역 반영에는 기존 집계 정책을 사용한다. 발행 전에는 0과 `lastCompletedAt=null`이다. `nextScheduledAt`은 이 프로필에서 예약 집계가 켜졌을 때만 반환한다. 개발·운영 서버의 기본 예약은 한국 시간 0·3·6·9·12·15·18·21시다. 로컬 프로필은 기본으로 예약을 실행하지 않는다.

`zoneCount`는 현재 서비스 권역 전체, `initialTierZoneCount`는 초기 급지가 있는 권역, `missingInitialTierZoneCount`는 초기 급지가 없는 권역이다. `voteBasedZoneCount`와 `collectingZoneCount`는 투표 기반 전환 여부로 나눈 수다. `initialGradeCounts`는 초기 급지 1.0~1.9, 2.0~2.9, 3.0~3.9, 4.0~4.9, 5.0~5.9의 다섯 구간별 수다. 이 값들은 DB에서 계산하며 시안의 162·133·80 같은 예시 수치를 사용하지 않는다. 전환 조건은 유효표 50표, 서로 다른 방문자 10명, 권역 간 유효표 20표 모두 충족이다.

선택 기록과 발행된 유효표 수, 다음 예약 시각의 차이는 [월드컵 예약 집계와 지도 상태 Q&A](../learning/backend/q-and-a/worldcup-rating-schedule-and-map-status.md)에 정리했다.

시안의 `배치표 1.1` 고정 날짜와 배치표 원본에만 있는 권역 수는 현재 서비스 DB에 출처·발행일로 저장돼 있지 않다. 현재 응답만으로 이 문구와 날짜를 정확하게 표시할 수 없으므로 프런트 화면에서는 `초기 급지`로 안내하고 날짜를 임의로 채우지 않는다. 원본 배치표를 별도 제품 데이터로 노출하기로 결정하면 그 출처와 날짜를 저장하는 별도 작업이 필요하다.

기존 `app.worldcup-cors.allowed-origins` 설정을 지도 조회 경로에도 적용한다. 프런트엔드가 같은 출처의 프록시를 쓰면 CORS 설정이 필요 없고, 다른 출처에서 직접 호출할 경우 이 허용 목록을 사용한다.
