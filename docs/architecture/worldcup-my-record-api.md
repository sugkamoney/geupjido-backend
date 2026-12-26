# 월드컵 내 기록 요약 API

- 관련 이슈는 [#258](https://github.com/sugkamoney/geupjido-backend/issues/258)과 [프런트 요청 #254](https://github.com/sugkamoney/geupjido-backend/issues/254)다.
- 마지막 60판 결과 상세는 [60판 결과 API](worldcup-sixty-round-result.md#내-기록에서-마지막-완료-결과-열기)에서 조회한다.

## 요청과 응답

`GET /api/v1/worldcup/me`는 익명 방문자 쿠키 `gjd_uid`에 해당하는 내 기록 요약을 HTTP 200으로 반환한다. 응답은 `Cache-Control: no-store`다. 유효한 쿠키가 없는 방문자는 이름·번호·마지막 완료 날짜가 `null`이고, 누적·오늘 완료 판 수는 0, 오늘 남은 판 수는 60이다. 다음 반영 예정 시각은 개인 진행에 관계없이 안내한다. 익명 쿠키는 월드컵 시작 요청에서 발급한다.

```json
{
  "displayName": "익명의 벚나무",
  "displayNumber": "0234",
  "totalCompletedRounds": 139,
  "todayCompletedRounds": 19,
  "todayRemainingRounds": 41,
  "nextScheduledAt": "2026-12-26T09:00:00Z",
  "latestSixtyRoundResultDate": "2026-12-25"
}
```

| 필드 | 화면과 계산 기준 |
|---|---|
| `displayName` | 타임라인과 같은 익명 나무 이름. 타임라인에서 자신의 항목은 ‘나’로 표시한다. |
| `displayNumber` | `#0234`와 같이 표시할 네 자리 문자열. 같은 쿠키는 항상 같은 이름과 번호를 사용한다. 번호는 방문자 간에 겹칠 수 있다. |
| `totalCompletedRounds` | 지난 날짜부터 오늘까지 확정한 일반 월드컵 선택과 넘김의 합계. |
| `todayCompletedRounds`, `todayRemainingRounds` | 한국 시간 기준 오늘 확정한 판 수와 하루 60판 중 남은 판 수. |
| `nextScheduledAt` | 다음 민심 급지 반영 예정 시각. 지도 상태 API와 같은 예약 값을 사용하고, 배치가 비활성화되면 `null`이다. |
| `latestSixtyRoundResultDate` | 가장 최근 일반 월드컵 60판이 완료된 한국 날짜. 완료 이력이 없으면 `null`이다. 유형이 없는 완료 결과에도 날짜가 있다. |

## 집계와 저장된 결과

누적 판 수는 `worldcup_game`에서 해당 방문자의 `GENERAL` 게임을 고른 뒤 각 게임의 `worldcup_vote`와 `worldcup_skip` 행 수를 합산한다. 권역 상세 단지 비교와 아직 확정하지 않은 판은 집계에서 제외한다. [비교 기록](worldcup-personal-history-api.md)의 `totalCount`는 최근 최대 100건의 실제 선택을 세므로, 누적 판 수는 원본 선택·넘김에서 집계한다.

오늘 판 수는 기존 진행 서비스에서 읽는다. 누적 판 수와 오늘 진행, 마지막 완료 날짜를 같은 읽기 트랜잭션에서 조회한다. 그날의 진행 판 수는 한국 자정에 초기화되며, 누적 판 수와 마지막 완료 날짜는 이전 기록을 이어받는다.

마지막 결과 날짜는 `worldcup_latest_sixty_round_result.result_date`에서 읽는다. 저장 행이 없다면 기존 판 기록에서 가장 최근 일반 월드컵 60판 완료일을 조회한다. 조회한 날짜로 버튼을 표시하고, 사용자가 결과를 열면 `GET /api/v1/worldcup/results/60/latest`에서 전체 결과를 받는다. 필요한 과거 결과 복원과 저장은 상세 API에서 이루어진다.
