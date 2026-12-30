# 공식 한강 수면 적용 범위 확대

압구정·옥수 시범 적용 이후 나머지 강변 권역의 표시 경계를 조사했다. 개발 서버 서비스 권역 282곳을 대상으로 한강 본류와 후보 경계를 대조한 결과, 공식 수면과 면적으로 겹치는 권역이 40곳이었다. 기존 적용 2곳과 신규 38곳으로 구성된다. 신규 38곳에는 성민님이 제보한 11곳과 추가로 확인한 27곳이 포함된다. [프런트 요청 #267](https://github.com/sugkamoney/geupjido-backend/issues/267) · [압구정·옥수 시범 적용](2026-12-26-han-river-display-boundary.md)

## 공식 자료와 계산 기준

- 환경공간정보서비스 2025년 세분류 토지피복지도 `EGIS:lv3_2025y`의 WFS `GetFeature`에서 하천 분류 `711` 도형을 받았다. 공공데이터포털의 공식 하천 공간정보에서 국가하천 한강 `1000010`의 경계를 가져와 한강 본류 수면을 구분했다. [토지피복지도 서비스](https://aid.mcee.go.kr/api/land.do) · [공식 하천 공간정보](https://www.data.go.kr/data/15165046/fileData.do)
- 동일한 공식 수면 도형 ID를 합치고 본류 경계와 겹치는 면을 구해 WGS84 GeoJSON으로 정리했다. 최종 파일에는 도형 275개가 들어 있다. 권역과의 겹침 여부는 PostGIS에서 면적이 양수인지를 확인했다.
- `V34`와 기존 `apply_han_river_display_boundary.py`로 `zone.display_polygon`을 계산한다. 상세 API가 지도에 칠할 도형을 반환하고, 단지 소속 판정·지도 범위 조회·`areaSquareMeters`는 원본 `zone.polygon`을 사용한다. [지도 API 계약과 적재 절차](../architecture/map-tab-api.md#공식-한강-수면-적용)
- #267 제보 좌표 중에는 공식 자료에서 도로로 분류된 지점도 있다. 적용 대조점은 각 권역의 실제 공식 수면 내부에서 잡았다. 강 위 교량은 토지피복 분류 기준에 따라 처리한다.

## 신규 적용 권역 38곳

| 지역 | 대상 권역 ID |
| --- | --- |
| 강서구 | `gangseo-banghwa`, `gangseo-magok`, `gangseo-gayang`, `gangseo-yeomchang` |
| 마포구 | `mapo-sangam`, `mapo-gwangheungchang`, `mapo-yonggang` |
| 영등포구 | `yeongdeungpo-yangpyeong`, `yeongdeungpo-dangsan`, `yeongdeungpo-yeouido` |
| 용산구 | `yongsan-wonhyo`, `yongsan-ichon-west`, `yongsan-ichon`, `yongsan-seobinggo`, `yongsan-hannam` |
| 동작구 | `dongjak-noryangjin`, `dongjak-bon`, `dongjak-heukseok` |
| 서초구 | `seocho-banpo`, `seocho-jamwon` |
| 강남구 | `gangnam-cheongdam`, `gangnam-samseong` |
| 성동구 | `seongdong-seongsu` |
| 광진구 | `gwangjin-jayang`, `gwangjin-guui`, `gwangjin-gwangjang` |
| 송파구 | `songpa-jamsil`, `songpa-sincheon`, `songpa-pungnap` |
| 강동구 | `gangdong-cheonho`, `gangdong-godeok`, `gangdong-gangil` |
| 김포시 | `gg-41570-074` |
| 고양시 | `gg-41287-083`, `gg-41281-078` |
| 구리시 | `gg-41310-092` |
| 하남시 | `gg-41450-016`, `gg-41450-018` |

## 검증

- 공식 WMS로 교차 영역 내부의 대조점 40개가 전부 하천 `711`에 해당하는지 다시 확인했다. 미사 약 371만㎡, 여의도 약 368만㎡, 김포 운양 약 266㎡가 공식 한강 수면과 겹쳤다. 이 수치는 개발 서버 공개 API의 소수점 6자리 경계로 계산한 사전 검토값이다.
- 격리 PostGIS에서 기존 스크립트를 미리보기로 실행해 신규 38권역의 표시 면과 내부 링을 확인했다. 결과 도형은 모두 유효했고, 원본 권역 안에 있던 단지 핀 가운데 표시 경계 밖으로 나가는 핀은 0개였다. 미리보기는 롤백됐다.
- 기존 압구정·옥수의 공개 표시 면을 새 원본과 대조하니 좁은 경계 구간에 각각 약 552㎡·182㎡가 겹쳤다. 두 권역의 후속 적용은 [시범 권역 경계 보완 기록](2026-12-30-han-river-pilot-remaining-water.md)에 정리했다.

## 개발 DB 적재와 공개 API 확인

- 2026-12-28 개발 DB에서 `V34` 적용과 신규 38권역의 기존 표시 경계가 모두 `NULL`인 것을 확인했다. 대상 권역 ID와 원본 경계·중심의 식별값, 이전 표시 경계 값을 저장해 둔 뒤 롤백 미리보기를 실행했다. 미리보기와 저장 시점의 원본 경계 및 이전 표시 경계가 일치했고, 대조점과 단지 핀을 다시 확인한 후 38행을 커밋했다.
- 개발 서버 권역 상세 API를 직접 호출했다. 신규 38곳에서 HTTP 200과 유효한 WGS84 `MultiPolygon`을 받았고, 각 공식 수면점은 API 표시 경계에서 빠졌다. 신규 38곳의 단지 핀 792개는 ID와 위치가 적용 전과 같았으며 원본 경계 안에 있던 핀의 표시 경계 이탈은 0개였다.
- 원본 권역 면적과 지도 범위 교차 조회를 적용 전후로 대조했다. 기존 압구정과 옥수의 공개 표시 도형을 함께 검사했다. 전체 지도 계약 검증에서 권역 282곳과 단지 핀 5,610개의 응답을 확인했고 좌표 누락은 0건이었다. `./gradlew clean build`도 통과했다.

권역별 면적·대조점 CSV와 WFS 원본, 적용용 GeoJSON은 로컬 `data/location/boundary/han-river-267-20261228/`에 보관한다. 원천 자료와 로컬 운영 증적은 디렉터리의 Git 제외 규칙을 따른다.
