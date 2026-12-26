"""검토한 공식 한강 수면을 지정 권역의 지도 표시 경계에 적용한다."""

import argparse
import csv
import io
import json
import subprocess
from pathlib import Path


def read_water_geometries(path: Path) -> list[str]:
    data = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict) or data.get("type") != "FeatureCollection":
        raise ValueError("수면 자료는 GeoJSON FeatureCollection이어야 합니다.")
    if data.get("crs") is not None:
        raise ValueError("수면 자료를 WGS84 GeoJSON(RFC 7946)으로 변환해 주세요.")
    features = data.get("features")
    if not isinstance(features, list) or not features:
        raise ValueError("수면 자료에 하천 도형이 없습니다.")

    geometries = []
    for number, feature in enumerate(features, start=1):
        if not isinstance(feature, dict) or feature.get("type") != "Feature":
            raise ValueError(f"{number}번 항목의 GeoJSON Feature 형식이 올바르지 않습니다.")
        properties = feature.get("properties")
        if not isinstance(properties, dict) or str(properties.get("l3_code")) != "711":
            raise ValueError(f"{number}번 도형의 토지피복 분류는 하천(711)이어야 합니다.")
        geometry = feature.get("geometry")
        if not isinstance(geometry, dict) or geometry.get("type") not in ("Polygon", "MultiPolygon"):
            raise ValueError(f"{number}번 하천 도형은 Polygon 또는 MultiPolygon이어야 합니다.")
        geometries.append(json.dumps(geometry, separators=(",", ":"), allow_nan=False))
    return geometries


def copy_values(table_column: str, values: list[str]) -> str:
    rows = io.StringIO()
    writer = csv.writer(rows, lineterminator="\n", quoting=csv.QUOTE_ALL)
    writer.writerows((value,) for value in values)
    return f"COPY {table_column} FROM STDIN WITH (FORMAT csv);\n{rows.getvalue()}\\.\n"


def build_sql(geometries: list[str], zone_ids: list[str], apply: bool) -> str:
    return "".join((
        """
BEGIN;
SET LOCAL client_encoding = 'UTF8';
CREATE TEMP TABLE han_river_water (
    geojson jsonb NOT NULL,
    geom geometry(Geometry, 4326) GENERATED ALWAYS AS (ST_GeomFromGeoJSON(geojson)) STORED NOT NULL,
    CONSTRAINT chk_han_river_water_geometry CHECK (
        NOT ST_IsEmpty(geom) AND ST_IsValid(geom)
        AND ST_XMin(geom) >= -180 AND ST_XMax(geom) <= 180
        AND ST_YMin(geom) >= -90 AND ST_YMax(geom) <= 90
    )
) ON COMMIT DROP;
CREATE TEMP TABLE han_river_target (id varchar(50) PRIMARY KEY) ON COMMIT DROP;
""",
        copy_values("han_river_water(geojson)", geometries),
        copy_values("han_river_target(id)", sorted(set(zone_ids))),
        """
-- 계산부터 저장까지 원본 경계가 갱신되지 않도록 대상 행을 잠근다.
DO $$
DECLARE
    missing_zone_ids text;
BEGIN
    WITH locked_zone AS (
        SELECT z.id FROM zone z JOIN han_river_target target ON target.id = z.id
        ORDER BY z.id FOR NO KEY UPDATE OF z
    )
    SELECT string_agg(target.id, ', ' ORDER BY target.id) INTO missing_zone_ids
    FROM han_river_target target LEFT JOIN locked_zone ON locked_zone.id = target.id
    WHERE locked_zone.id IS NULL;
    IF missing_zone_ids IS NOT NULL THEN
        RAISE EXCEPTION '지정한 권역 ID를 찾을 수 없습니다 (%)', missing_zone_ids;
    END IF;
END;
$$;

CREATE TEMP TABLE han_river_mask ON COMMIT DROP AS
SELECT ST_UnaryUnion(ST_Collect(geom)) AS geom FROM han_river_water;

WITH difference AS (
    SELECT z.id, z.polygon, ST_Difference(z.polygon, mask.geom) AS land
    FROM zone z JOIN han_river_target target ON target.id = z.id
    CROSS JOIN han_river_mask mask
    WHERE ST_Intersects(z.polygon, mask.geom)
), display AS (
    SELECT target.id,
           CASE WHEN NOT ST_Equals(difference.polygon, difference.land) THEN
               ST_ForcePolygonCCW(ST_Multi(ST_CollectionExtract(
                   ST_ReducePrecision(difference.land, 0.000001), 3)))
           END AS polygon
    FROM han_river_target target LEFT JOIN difference ON difference.id = target.id
)
UPDATE zone z SET display_polygon = display.polygon
FROM display WHERE display.id = z.id AND z.display_polygon IS DISTINCT FROM display.polygon;

SELECT z.id AS zone_id,
       round(ST_Area(ST_Intersection(z.polygon, mask.geom)::geography)::numeric, 2)
           AS official_water_square_meters,
       ST_NumGeometries(visible.geom) AS polygon_count,
       (SELECT sum(ST_NumInteriorRings(d.geom)) FROM ST_Dump(visible.geom) d) AS hole_count,
       (SELECT count(*) FROM complex c
        WHERE c.zone_id = z.id AND ST_Covers(z.polygon, c.location)
          AND NOT ST_Covers(visible.geom, c.location)) AS pins_outside_after
FROM zone z JOIN han_river_target target ON target.id = z.id
CROSS JOIN han_river_mask mask
CROSS JOIN LATERAL (SELECT COALESCE(z.display_polygon, z.polygon) AS geom) visible
ORDER BY z.id;
""",
        "COMMIT;\n" if apply else "ROLLBACK;\n",
    ))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--water-geojson", type=Path, required=True, help="검토한 공식 한강 수면 GeoJSON")
    parser.add_argument("--zone-id", action="append", required=True, help="대상 권역 ID, 여러 번 지정 가능")
    parser.add_argument("--container", help="컨테이너 안의 psql을 사용할 때 Docker 컨테이너 이름")
    parser.add_argument("--db-user", help="PostgreSQL 사용자")
    parser.add_argument("--database", help="PostgreSQL 데이터베이스 이름")
    parser.add_argument("--apply", action="store_true", help="검토 결과를 저장. 생략 시 롤백")
    args = parser.parse_args()

    try:
        sql = build_sql(read_water_geometries(args.water_geojson), args.zone_id, args.apply)
    except (OSError, ValueError) as error:
        parser.error(str(error))

    command = ["psql", "-X", "--no-password", "-v", "ON_ERROR_STOP=1"]
    if args.db_user:
        command.extend(("--username", args.db_user))
    if args.database:
        command.extend(("--dbname", args.database))
    if args.container:
        command = ["docker", "exec", "-i", "-u", "postgres", args.container, *command]

    try:
        subprocess.run(command, input=sql, encoding="utf-8", check=True)
    except FileNotFoundError as error:
        parser.exit(1, f"{error.filename} 실행 파일을 찾을 수 없습니다.\n")
    except subprocess.CalledProcessError as error:
        parser.exit(error.returncode, "공식 수면 적용 중 오류가 발생했습니다.\n")


if __name__ == "__main__":
    main()
