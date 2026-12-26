# 월드컵 개인 선택 기록 API

- 관련 이슈는 [개인 기록 API #236](https://github.com/sugkamoney/geupjido-backend/issues/236)과 [페이지 크기·시·구 이름 보완 #261](https://github.com/sugkamoney/geupjido-backend/issues/261)이다.
- 화면 연결: [개발 API 프런트엔드 연동](dev-api-frontend-handoff.md)
- 2026-12-12 `main` 병합과 개발 서버 배포가 완료됐다. 현재 응답 스키마는 [개발 서버 OpenAPI](https://dev-api.geupjido.site/v3/api-docs)에서 확인한다.

## 요청과 응답

`GET /api/v1/worldcup/selections/history?page=1`은 `gjd_uid` 익명 방문자 쿠키의 일반 월드컵 **실제 선택**을 지난 날짜까지 최신순으로 반환한다. `page`는 1부터 시작하며 한 페이지에는 최대 4건이 들어간다. `zoneId`를 생략하면 전체 기록이며, 지정하면 그 권역이 등장한 **권역 간 대결**만 남긴다. 필터를 먼저 적용한 다음 최근 100건으로 제한하고 페이지를 나눈다.

```http
GET /api/v1/worldcup/selections/history?page=1&zoneId=zone-a
Cookie: gjd_uid=<서버가 발급한 익명 방문자 쿠키>
```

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
      "left": {
        "complexId": "complex-a",
        "name": "왼쪽 단지",
        "zoneId": "zone-a",
        "zoneName": "왼쪽 권역",
        "cityName": "강남구"
      },
      "right": {
        "complexId": "complex-b",
        "name": "오른쪽 단지",
        "zoneId": "zone-b",
        "zoneName": "오른쪽 권역",
        "cityName": "분당구"
      },
      "selectedComplexId": "complex-a",
      "consensus": {
        "state": "VISIBLE",
        "selectedPercent": 82,
        "validVoteCount": 11
      }
    }
  ]
}
```

위 값은 응답 형태를 설명하는 **가상 예시**다. `selectedComplexId`로 왼쪽과 오른쪽 중 내가 고른 카드를 표시한다. `selectedAt`은 당시 선택 시각이며, `left`·`right`의 단지·권역·시·구 이름은 저장된 대진 카드에서 읽는다. 권역 ID는 투표 시 저장한 값을 사용한다. 이전 카드에 권역 이름이나 `cityName`이 없으면 해당 권역과 그 권역에 연결된 시·구에서 이름을 가져온다.

`totalCount`는 전체 또는 권역 필터에 맞는 **최근 최대 100건**의 수다. `pageSize`는 4, `totalPages`는 `ceil(totalCount / 4)`다. 기록이 없으면 `totalPages`는 0이다. 범위를 벗어난 페이지에는 `items: []`를 주되 같은 `totalCount`·`totalPages`를 반환한다. 쿠키가 없거나 유효하지 않으면 새 쿠키 발급 없이 빈 페이지를 반환한다. `page < 1` 또는 빈 `zoneId`는 400 `INVALID_REQUEST`다. 응답은 `Cache-Control: no-store`다.

## 포함 범위

전체 목록에는 `GENERAL` 모드의 `CROSS_ZONE`과 `WITHIN_ZONE` 실제 선택이 모두 들어간다. 권역 필터에는 저장된 대진 종류가 `CROSS_ZONE`이고 양쪽 투표 권역 ID가 다른 선택 중, 해당 권역이 어느 한쪽에 있는 판만 들어간다. 건너뛰기는 선택 행이 없어 제외하고, 별도 `ZONE_COMPLEX` 모드도 제외한다. 10판 게임을 아직 완료하지 않아도 이미 확정한 선택은 나타난다.

이 목록은 방문자가 **실제로 선택한 기록**이다. 동일 방문자의 같은 날 같은 단지 쌍 중복 선택도 개인 기록에는 각각 남을 수 있다. 지도 API의 전체 기간 권역별 누적치는 이 목록의 100건 제한과 무관하게 계산한다. 공개 최근 20건을 보여주는 [타임라인 API](worldcup-timeline-api.md)와도 범위가 다르다.

## 조회 시점의 같은 선택 비율

`consensus`는 기록을 조회하는 **현재** 저장된 단지 쌍의 전체 유효표다. 왼쪽·오른쪽 순서를 바꿔도 같은 쌍으로 취급한다. 한 익명 방문자가 한국 날짜(`Asia/Seoul`)에 같은 쌍에 여러 번 선택했다면 가장 먼저 저장한 한 표만 유효하다. 다음 날 같은 방문자의 선택은 새 유효표가 되지만 서로 다른 방문자 수는 늘지 않는다.

서로 다른 방문자 ID가 **10개 이상**이면 `state=VISIBLE`이고 `selectedPercent`는 **내가 골랐던 단지**의 유효표 수를 전체 유효표 수로 나눈 정수 반올림 비율이다. `validVoteCount`는 유효한 선택 **표** 수이며 방문자 수가 아니다. 예를 들어 방문자 10명이 여러 날짜에 11개의 유효표를 만들고 그중 내가 고른 쪽이 9표라면 `selectedPercent=82`, `validVoteCount=11`이다. 화면에는 `같은 선택 82% · 11표`처럼 표시할 수 있다.

방문자가 9명 이하이면 다음처럼 비율과 표 수를 함께 숨긴다. 기록 자체는 볼 수 있다.

```json
{
  "consensus": {
    "state": "COLLECTING",
    "selectedPercent": null,
    "validVoteCount": null
  }
}
```

한 페이지의 최대 4개 단지 쌍을 묶어 조회한다. 기록과 현재 비율은 하나의 읽기 트랜잭션에서 같은 DB 시점으로 계산한다. 이후 투표가 쌓이면 같은 과거 기록을 다시 열 때 조회 시점의 `consensus`가 달라질 수 있다. 급지 발행 때의 **권역별** 50표·10명·20표 조건과 이 **단지 쌍별** 비율 공개 10명 조건은 서로 다른 기준이다.

## 검증

단위 테스트는 페이지·무쿠키·9명 미공개·표 수와 방문자 수 차이·잘못된 요청을 확인한다. 로컬 PostgreSQL·PostGIS 통합 테스트는 일반/권역 단지 비교 모드, 건너뛰기와 타인 선택 제외, 저장된 카드와 시각, 현재 시·구 이름을 사용하는 이전 카드, 전체/권역 필터, 필터 후 100건 제한과 4건 페이지, 좌우 반전·동일 방문자의 같은 날 중복 및 다음 날 유효표, 9명과 10명 경계, 무쿠키 응답과 OpenAPI 경로를 확인한다.
