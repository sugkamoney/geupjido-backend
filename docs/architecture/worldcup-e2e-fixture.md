# 월드컵 유즈케이스 E2E 격리 환경과 고정 시드

- 구현 이슈: [#246](https://github.com/sugkamoney/geupjido-backend/issues/246)
- 상위 요청: [#245](https://github.com/sugkamoney/geupjido-backend/issues/245)
- 후속 작업: 방문자·시각·발행 상태를 바꾸는 테스트 전용 제어 API

## 목적과 격리 경계

프런트가 실제 백엔드 API에 붙는 월드컵 유즈케이스를 빈 PC나 CI에서 재현한다. [전용 Compose](../../compose.e2e.yml)는 `geupjido-e2e` 프로젝트의 PostGIS·Redis·API를 만들며 기존 `compose.yml`의 컨테이너와 볼륨을 사용하지 않는다. DB·Redis 포트는 호스트에 열지 않고 API만 `127.0.0.1:18080`에 연다. 공유 개발 RDS, 개발 EC2, 외부 수집 API 키와 연결하지 않는다.

`e2e` 프로필은 PostgreSQL·PostGIS와 Flyway를 사용한다. 일반 JUnit의 H2 `test` 프로필과 다르다. 기존 버전 마이그레이션 뒤 [전용 반복 마이그레이션](../../src/main/resources/db/e2e/R__worldcup_fixture.sql)이 가상 데이터를 적재한다. 이 SQL은 DB 이름이 `geupjido_e2e`가 아니면 실패한다. 테스트 쿠키는 기본 HTTP 실행에서 `Secure=false`이고, 수집·급지 발행·주간 리포트 예약 작업은 실행하지 않는다.

## 빈 환경에서 실행

Docker와 Docker Compose가 필요하다. 저장소 루트에서 실행한다.

```bash
docker compose -f compose.e2e.yml down --volumes
docker compose -f compose.e2e.yml up -d --build --wait
python3 -B scripts/test/worldcup-e2e-fixture-smoke.py
```

첫 명령은 **E2E 프로젝트의 데이터만** 지워 매번 같은 빈 상태에서 시작한다. 다른 로컬 DB와 공유 개발 DB는 변경하지 않는다. `up`은 백엔드 이미지를 빌드하고 PostGIS·Redis·API가 준비될 때까지 기다린다. 마지막 명령은 실제 HTTP로 지도 조회·검색, 권역·대체 권역, 일반 4:6 대진·권역 단지 비교·대표 거래·OpenAPI를 확인하며, 격리 DB에 게임을 두 건 만든다.

- API: `http://localhost:18080`
- OpenAPI JSON: `http://localhost:18080/v3/api-docs`
- Swagger UI: `http://localhost:18080/swagger-ui/index.html`
- 로그: `docker compose -f compose.e2e.yml logs -f api`
- 종료 및 데이터 삭제: `docker compose -f compose.e2e.yml down --volumes`

기존 데이터에서 계속 테스트하려면 `down --volumes`를 생략할 수 있다. **같은 결과를 다시 확인할 때는 볼륨을 지우고 재시작**한다. 시드 SQL이 바뀐 경우에도 볼륨을 지워 새 기준으로 시작한다. 단지 쌍의 정확한 순서는 애플리케이션을 시작할 때 고정한 난수 시드 `246`과 API 호출 순서에 따라 결정된다. 같은 빈 상태에서 같은 순서로 호출하면 첫 게임 대진의 SHA-256이 같다. 병렬 테스트에는 별도 Compose 프로젝트(`-p`)와 호스트 포트(`E2E_API_PORT`)를 지정하고, 스모크 스크립트에는 `E2E_BASE_URL`로 같은 포트를 알려주거나 순차 실행한다.

## 시드 데이터

이름·주소·좌표·가격은 전부 **검증용 가상 값**이다. 실제 아파트나 거래를 뜻하지 않는다. `region`은 서울과 경기 두 건, `city`는 검증서울구(`1199900000`)와 검증경기시(`4199900000`) 두 건이다. 모든 권역에 지도용 PostGIS 경계와 중심점이 있다.

| 권역 ID | 화면 이름 | 지역 | 현재/초기 급지 | 활성 단지 | `canStart` | 대체 권역 |
|---|---|---|---:|---:|---|---|
| `e2e-seoul-a` | 검증가 | 서울 | 2.0 / 2.0 | 5 | true | 해당 없음 |
| `e2e-seoul-b` | 검증나 | 서울 | 2.1 / 2.1 | 5 | true | 해당 없음 |
| `e2e-seoul-c` | 검증다 | 서울 | 2.2 / 2.2 | 5 | true | 해당 없음 |
| `e2e-gyeonggi-a` | 검증라 | 경기 | 2.2 / 2.2 | 5 | true | 해당 없음 |
| `e2e-seoul-limited` | 검증미달 | 서울 | 3.0 / 3.0 | 2 | false | 검증가 |
| `e2e-seoul-isolated` | 검증고립 | 서울 | 없음 / 없음 | 0 | false | 없음 |

각 단지 ID는 `{권역 ID}-01`부터 시작한다. 이름은 `{권역 이름} 단지 1`처럼 구성된다. 활성 단지 네 권역은 각각 5곳, 검증미달은 2곳으로 총 22곳이다. 모든 활성 단지의 대표 면적은 84.00㎡이고 계약일은 2026-11-02부터 단지 번호에 따라 하루씩 증가한다. 세대수·사용승인 연도·대표 가격은 다음 표의 첫 값에서 단지 번호가 1 증가할 때마다 각각 **250세대·3년·6,000만원**씩 증가한다. 가격은 DB의 만원 단위다.

| 권역 | 1번 단지 세대수 | 1번 단지 사용승인 연도 | 1번 단지 대표 가격 |
|---|---:|---:|---:|
| 검증가 | 700 | 1999 | 60,000만원 |
| 검증나 | 750 | 2000 | 63,000만원 |
| 검증다 | 800 | 2001 | 66,000만원 |
| 검증라 | 850 | 2002 | 69,000만원 |
| 검증미달 | 650 | 2003 | 50,000만원 |

대표 값은 `complex`의 카드 필드에 들어가고, 대응하는 `apartment_trade` 가상 거래도 한 건씩 저장한다. `zone_adjacency`에는 검증가 ↔ 검증미달 한 쌍만 있다. 시작 가능한 네 권역은 초기 급지 차이가 최대 0.2이고 단지 쌍도 충분하므로 일반 게임의 같은 권역 4판·다른 권역 6판을 생성할 수 있다. 별도 권역 단지 비교는 검증가의 5개 단지로 10판을 만든다.

## WebKit의 Secure 쿠키를 확인할 때

일반 Chromium 검증은 위 HTTP 주소로 충분하다. `gjd_uid; Secure`가 필요한 WebKit 검증에는 프런트와 백엔드를 **한 HTTPS 출처**로 묶는다. 이 선택적 단계는 로컬 Caddy와 신뢰된 로컬 인증서를 사용하며 AWS 리소스나 서비스 설정을 추가하지 않는다.

1. 프런트의 빌드 또는 미리보기 서버를 `127.0.0.1:5173`에 띄운다. 프런트의 `/api` 프록시는 이 단계에서 사용하지 않는다.
2. `E2E_COOKIE_SECURE=true docker compose -f compose.e2e.yml up -d --build --force-recreate --wait`로 E2E API만 `Secure` 쿠키 설정으로 다시 시작한다.
3. 호스트에서 `caddy run --config scripts/test/e2e/Caddyfile --adapter caddyfile`을 실행한다. [Caddy 설정](../../scripts/test/e2e/Caddyfile)은 `/api/*`와 OpenAPI·헬스 경로를 E2E API로, 나머지를 프런트 미리보기로 전달한다.
4. Caddy의 로컬 CA를 시험 브라우저가 신뢰하도록 `caddy trust`를 실행하고 `https://localhost:8443`으로 접속한다. CI에서 인증서를 신뢰할 수 없으면 Playwright의 해당 테스트 컨텍스트에 `ignoreHTTPSErrors`를 설정한다.

이때 페이지와 `/api` 요청의 출처가 모두 `https://localhost:8443`이어야 한다. 백엔드가 발급한 `Secure; HttpOnly; SameSite=Lax` 쿠키를 프런트 JavaScript에서 직접 읽지 않고 브라우저가 다음 요청에 보내는지 확인한다. Caddy는 WebKit 검증용 선택 사항이다. 로컬 Caddy 설치와 인증서 신뢰 작업은 이 절차를 실행하는 PC에만 영향을 준다.

## 후속 제어 API와의 경계

이 단계에는 전체 초기화 HTTP API, 시각 이동, 29·30·59·60판 사전 구성, 방문자 9·10명 비율 설정, 급지 발행 실행 API가 없다. 현재는 볼륨 초기화로만 시작 상태를 되돌린다. 후속 이슈에서 제어 API를 설계할 때도 이 격리 환경에서만 활성화하고 공유 개발·운영 프로필에는 노출하지 않는다. 네트워크 오류와 화면 전환 시간은 프런트 Playwright에서 검증한다.
