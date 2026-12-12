# 월드컵 개인 결과 입력 기록

- 관련 이슈: [#224](https://github.com/sugkamoney/geupjido-backend/issues/224)
- 선행 작업: [초기 급지 카드 스냅샷 #218](../history/2026-12-12-worldcup-initial-tier-snapshot.md), [월드컵 게임 API](worldcup-game-api.md)
- 이 문서는 **내부 조회 계약**이다. 30판 결과의 계산·공개 계약은 [월드컵 30판 결과 API](worldcup-thirty-round-result.md)를 따르며, 60판 결과 API는 아직 없다.

## 읽는 범위와 순서

`WorldcupResultInputService.loadForDay(anonymousId, date)`는 지정한 익명 방문자의 한국 날짜(`Asia/Seoul`)에 시작한 `GENERAL` 게임만 읽는다. `worldcup_game.started_at`은 날짜 시작 시각 이상, 다음 날짜 시작 시각 미만이며 게임은 `started_at`, `id` 순으로 정렬한다. 권역 상세의 `ZONE_COMPLEX` 게임과 다른 방문자·날짜의 게임은 포함하지 않는다.

게임마다 저장된 10판의 순서를 유지하고, 선택 또는 건너뛰기가 **확정된 판만** 결과 입력으로 반환한다. `dailyRoundNumber`는 `앞선 일반 게임 수 × 10 + 게임 안 판 번호`다. 미확정 판을 건너뛰어 번호를 당겨 쓰지 않는다. 예를 들어 첫 게임의 1판 선택·2판 건너뛰기, 다음 게임의 1판 선택은 하루 판 번호 `1, 2, 11`로 읽는다. 30판 결과는 1~30, 60판 결과는 1~60 범위를 이 번호로 구분할 수 있다.

| 입력 필드 | 의미 |
|---|---|
| `dailyRoundNumber`, `gameId`, `gameRoundNumber` | 날짜 안 순서, 저장 게임 식별자, 게임 안 1~10판 번호 |
| `matchup` | `worldcup_game.matchups` JSON에 저장한 대진 종류와 양쪽 카드. 당시 단지·권역·초기 급지·세대 수·승인연도·대표 거래 면적·가격을 포함 |
| `decision` | `SELECTED`(실제 선택) 또는 `SKIPPED`(건너뛰기) |
| `selectedComplexId` | 실제 선택한 단지 ID. 건너뛰기에는 `null` |
| `decidedAt` | 실제 선택 시각 또는 건너뛴 시각 |

건너뛰기는 하루 판 번호를 차지하지만 개인 결과의 선택 비율 분자·분모에 넣지 않는다. 이후 결과 계산기는 `decision`으로 이를 구분한다. 이 조회는 30판의 같게/다르게나 60판 성향 점수를 아직 계산하지 않는다.

## 과거 결과를 재현하는 기준

결과 입력의 양쪽 카드는 저장된 대진 JSON에서만 읽는다. 조회 시점의 `zone.tier`, `zone.initial_tier`, `complex.households`, `complex.price` 또는 새 실거래로 과거 대진을 다시 만들지 않는다. 게임 생성 후 공개 급지나 대표 가격이 바뀌어도 과거 카드 값은 그대로다. 선택·건너뛰기는 각각 `worldcup_vote`·`worldcup_skip`에서 읽고, 서로 같은 판에 저장돼 있으면 데이터 오류로 처리한다.

#218 이전 형식의 게임에는 카드의 `initialTier`, `zoneId`, `regionCode`가 없을 수 있다. 조회 결과에서도 이 값은 `null`이며 현재 공개 급지나 현재 DB 값으로 채우지 않는다. 필요한 값이 없는 판을 각 지표에서 어떻게 제외·표시할지는 30판·60판 결과 API에서 결정한다.

게임 목록과 각 게임의 선택·건너뛰기는 읽기 전용 `REPEATABLE_READ` 트랜잭션에서 조회해, 조회 도중 다른 판이 저장되더라도 하나의 DB 시점에 맞춘 입력을 얻는다. 기존 `(anonymous_id, started_at)` 인덱스를 이용하며, 정상적인 하루 게임은 최대 6개라 각 게임의 기록을 별도로 읽어도 조회 범위가 제한된다. 새 테이블·마이그레이션·외부 API는 추가하지 않는다.

## 검증

로컬 PostgreSQL·PostGIS 통합 테스트에서 게임 시작 순서와 판 번호, 날짜 경계, 별도 단지 비교 모드·다른 방문자 제외, 선택·넘김 구분, 현재 급지·가격 변경 뒤 카드 재현, 이전 형식 JSON의 누락 필드 보존을 확인한다.
