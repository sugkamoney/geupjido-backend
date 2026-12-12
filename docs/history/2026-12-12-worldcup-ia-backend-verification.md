# 월드컵 IA-09 백엔드 검증

- 관련 이슈: [#242](https://github.com/sugkamoney/geupjido-backend/issues/242)
- 날짜: 2026-12-12
- 대상: 로컬 PostgreSQL 16.2·PostGIS 3.4, Redis 7, Java 21. 공유 개발 DB에는 검증용 투표를 쓰지 않았다.

## 검증 범위와 결과

| IA-09 항목 | 근거 | 결과 |
| --- | --- | --- |
| 일반 대진 유형과 여섯 성향의 대상 표본 | `MatchGenerationServiceTest`, 새 `WorldcupIaMatchDistributionIT` | 로컬 실제 후보를 고정 시드로 60게임 생성. 각 게임 권역 간 6판·같은 권역 4판, 총 360·240판. 성향별 대상 판수는 아래 표. |
| 30판 0·1·9·10 비교 가능 판, 정확히 30%·70%, 29→30·재조회 | `WorldcupThirtyRoundCalculatorTest`, `WorldcupThirtyRoundResultApiIT` | 모두 넘김·비교 불가·표본 부족·결과 공개 경계와 저장 카드 재현 통과. |
| 60판 완료, 가격·면적 결측, 유형 근거 0, 네 지표의 최소 표본 | `WorldcupSixtyRoundCalculatorTest`, `WorldcupSixtyRoundResultApiIT` | 59→60판, 가격 차이 정확히 20%, 결측의 해당 조건만 제외, 여섯 유형과 4지표 계산 통과. |
| 한국 시간 자정과 일반·권역 단지 비교 분리 | `WorldcupDailyProgressServiceTest`, `WorldcupGameApiIT`, `WorldcupResultInputServiceIT` | 날짜 변경 뒤 새 진행과 첫 30/60판 입력 범위, 10·20·30·40·50·60판 경계 통과. |
| 내 선택 지도 0·1·4·5판, 30%·70%, 과거 누적 | `WorldcupSelectionMapCalculatorTest`, `WorldcupSelectionMapApiIT` | 권역 간 선택만 누적하고 같은 권역·건너뛰기·별도 모드 제외, 100건 이전 기록도 지도에 반영됨. |
| 개인 기록 100건·3건 페이지, 방문자 10명 공개 | `WorldcupPersonalHistoryApiIT`, `JdbcWorldcupPairRatioRepositoryIT` | 필터 후 최근 100건, 페이지 크기 3, 서로 다른 방문자 9→10명, 중복·좌우 반전 기준 통과. |
| 급지 전환 전후와 자동 발행 | `WorldcupVoteEligibilityPolicyTest`, `JdbcWorldcupVoteAggregationRepositoryIT`, `WorldcupRatingPublicationApiIT`, 격리 DB HTTP 스모크 | 50표·10명·권역 간 20표 경계, 저장된 권역·초기 급지 기준을 확인. 가상 방문자 10명의 일반 월드컵 HTTP 선택 90표(권역 간 50표) 저장. 예약 발행 전 `INITIAL`, 발행 후 지도·랭킹 `VOTE`, 검증 권역 90표·단지 순위 확인. |

위 선별 명령은 `RUN_POSTGIS_IT=true ./gradlew test`에 표의 관련 **16개 클래스**를 `--tests` 필터로 지정해 실행했다. **67개 테스트, 실패·오류·건너뜀 0건**이었다. 전체 `./gradlew clean build` 결과는 아래 최종 확인에 기록한다.

### 실제 후보의 60판 표본

`WorldcupIaMatchDistributionIT`는 현재 로컬 DB 후보에서 시드 `242`로 **60판 10세트(일반 게임 60개)**를 만든다. 각 판은 계산 대상 여부만 보려고 왼쪽을 선택했다고 가정한다. 아래 `대상` 수는 유형을 판별할 정보가 있는 판 수 `n`이며 실제 사용자의 지지 선택 `m`이나 유형 발생률이 아니다. 한 판은 여러 유형의 대상이 될 수 있어 열 합계가 600판이 될 필요는 없다.

| 유형 | 10세트 대상 합계 | 세트별 최소~최대 | 대상 0판 세트 |
| --- | ---: | ---: | ---: |
| 입지 근본파 | 183 | 16~21 | 0 |
| 신축 개척파 | 144 | 10~18 | 0 |
| 대단지 안정파 | 74 | 4~13 | 0 |
| 숨은 가치 발굴파 | 129 | 9~17 | 0 |
| 서울 중심파 | 103 | 4~14 | 0 |
| 수도권 생활권파 | 103 | 4~14 | 0 |

네 지표의 최소 대상 판수 충족 세트는 입지 10/10, 신축 10/10, 대단지 **7/10**, 가치 10/10이었다. 대단지 지표는 정상적인 60판 완료에도 `INSUFFICIENT`가 나올 수 있다. 현재 로컬 데이터와 이 시드의 관찰값이며 실제 사용자 대진 분포의 추정치로 사용하지 않는다. 테스트는 DB를 읽기만 한다.

## HTTP 검증 스크립트 수정

기존 [`worldcup-virtual-voters-smoke.py`](../../scripts/test/worldcup-virtual-voters-smoke.py)는 권역 안 단지 비교 `POST /zones/{zoneId}/games`로 시작한 뒤 일반 게임 `PUT /games/current/...`로 선택해 `404 GAME_NOT_FOUND`가 났다. 두 게임은 별도 모드이고 권역 안 단지 비교 표는 민심 급지 계산 대상도 아니다.

일반 게임 `POST /games`로 시작하도록 바로잡았다. 일반 게임의 기준 권역은 무작위이므로, **격리 복제 DB에서만** 첫 방문자 게임의 대진을 나머지 9명 게임에 복사한다. 모든 방문자의 선택·재조회는 HTTP와 서로 다른 쿠키로 수행한다. 대진 카드가 실제 DB 단지에 연결되고 한 권역에 50표·10명·권역 간 20표 기준을 채우는지 끝까지 확인할 수 있다. 실패·성공 시 검증 DB 삭제도 확인했다.

15초로 단축한 예약이 검증 중 두 번 이상 실행되면 랭킹의 `previousTier`는 초기 급지 대신 **직전 발행 급지**가 될 수 있다. 이를 무조건 초기 급지와 비교하던 검사는 발행 이력이 한 번뿐일 때만 적용하도록 수정했다. 실제 운영의 3시간 예약 설정은 변경하지 않았다.

## 최종 확인과 한계

```bash
env RUN_POSTGIS_IT=true ./gradlew test --tests com.geupjido.match.service.WorldcupIaMatchDistributionIT
python3 -B scripts/test/worldcup-virtual-voters-smoke.py
./gradlew clean build
git diff --check
```

PostGIS 분포 IT와 격리 DB HTTP 스모크는 통과했다. HTTP 스모크의 마지막 실행은 유효표 90표·방문자 10명·권역 간 50표, 발행 뒤 순위 단지 5곳을 확인했고 검증 DB가 삭제됐다. 권역 선택과 순위 단지 수는 고정 합격값이 아니다.

`./gradlew clean build`는 **성공**했다. XML 결과는 117개 클래스·456개 테스트, 실패·오류 0건, 건너뜀 126건이다. `RUN_POSTGIS_IT`가 없는 기본 빌드에서 선택형 PostGIS 통합 테스트가 건너뛰어지는 점을 선별 PostGIS 실행과 구분한다. `git diff --check`와 Python 스크립트 구문 검사도 통과했다. 실제 프런트 화면의 브라우저 연결, 공유 개발 서버에서의 실투표 발행, 3시간 간격의 장시간 동작은 이 검증에 포함되지 않는다. #217 답변도 게시하지 않았다.
