-- #274 검토한 복원 목록을 restore_seoul_gyeonggi_complexes.py로 주입한다.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL lock_timeout = '10s';
SELECT id FROM worldcup_rating_publication WHERE id = 1 FOR UPDATE;
LOCK TABLE complex, apartment_trade, apartment_trade_conflict, apartment_presale_trade
    IN SHARE ROW EXCLUSIVE MODE;

CREATE TEMP TABLE recovery_complex (
    id varchar(20) PRIMARY KEY, zone_id varchar(50) NOT NULL,
    legal_dong_code varchar(10) NOT NULL, source_legal_dong_code varchar(10) NOT NULL,
    name varchar(100) NOT NULL,
    address_jibun varchar(200) NOT NULL, address_road varchar(200),
    longitude double precision NOT NULL, latitude double precision NOT NULL,
    households integer NOT NULL CHECK (households > 0),
    building_count integer CHECK (building_count > 0), approval_date date,
    sale_type varchar(30) NOT NULL CHECK (sale_type IN ('분양', '혼합')), housing_type text
) ON COMMIT DROP;
COPY recovery_complex FROM STDIN WITH (FORMAT csv, HEADER MATCH);
/* COMPLEXES */
\.

CREATE TEMP TABLE recovery_identity (
    district_code varchar(5), legal_dong_name varchar(50), raw_apartment_name varchar(100),
    lot_number varchar(30), build_year smallint, complex_id varchar(20) NOT NULL
        REFERENCES recovery_complex (id),
    apt_seq text NOT NULL, review text NOT NULL,
    PRIMARY KEY (district_code, legal_dong_name, raw_apartment_name, lot_number, build_year)
) ON COMMIT DROP;
COPY recovery_identity FROM STDIN WITH (FORMAT csv, HEADER MATCH);
/* TRADE_IDENTITIES */
\.

CREATE TEMP TABLE recovery_recent_sale (
    district_code varchar(5) NOT NULL, legal_dong_name varchar(50) NOT NULL,
    raw_apartment_name varchar(100) NOT NULL, lot_number varchar(30) NOT NULL,
    build_year smallint NOT NULL, deal_date date NOT NULL, deal_amount bigint NOT NULL,
    exclusive_area numeric(12,6) NOT NULL, floor smallint, dealing_type varchar(30),
    is_canceled boolean NOT NULL, cancellation_date date, registration_date date,
    FOREIGN KEY (district_code, legal_dong_name, raw_apartment_name, lot_number, build_year)
        REFERENCES recovery_identity,
    UNIQUE NULLS NOT DISTINCT (district_code, legal_dong_name, raw_apartment_name,
        deal_date, exclusive_area, floor, deal_amount, is_canceled)
) ON COMMIT DROP;
COPY recovery_recent_sale FROM STDIN WITH (FORMAT csv, HEADER MATCH);
/* RECENT_SALES */
\.

CREATE TEMP TABLE recovery_right (
    complex_id varchar(20) REFERENCES recovery_complex (id), zone_id varchar(50) NOT NULL,
    district_code varchar(5), deal_year_month varchar(6), source_ordinal integer,
    deal_date date NOT NULL, deal_amount bigint NOT NULL, exclusive_area numeric(12,6) NOT NULL,
    floor smallint, legal_dong_name varchar(50) NOT NULL, raw_apartment_name varchar(100) NOT NULL,
    lot_number varchar(30), ownership_gbn varchar(10), is_canceled boolean NOT NULL,
    cancellation_date date, PRIMARY KEY (complex_id, district_code, deal_year_month, source_ordinal)
) ON COMMIT DROP;
COPY recovery_right FROM STDIN WITH (FORMAT csv, HEADER MATCH);
/* PRESALE_RIGHTS */
\.

CREATE TEMP TABLE recovery_point ON COMMIT DROP AS
SELECT s.*, ST_SetSRID(ST_MakePoint(longitude, latitude), 4326) AS location
FROM recovery_complex s;

DO $verify$
DECLARE
    invalid_ids text[];
BEGIN
    IF (SELECT count(*) FROM recovery_point WHERE legal_dong_code LIKE '11%') <> 95
        OR (SELECT count(*) FROM recovery_point WHERE legal_dong_code LIKE '41%') <> 204
        OR (SELECT count(*) FROM recovery_point) <> 299 THEN
        RAISE EXCEPTION '검토한 서울·경기 단지 수가 복원 목록과 다릅니다.';
    END IF;
    SELECT array_agg(s.id ORDER BY s.id) INTO invalid_ids
    FROM recovery_point s
    LEFT JOIN zone z ON z.id = s.zone_id
    LEFT JOIN city c ON c.id = z.city_id
    LEFT JOIN region r ON r.code = c.region_code
    WHERE NOT COALESCE(
        c.id = left(s.legal_dong_code, 5)
        AND c.id = left(s.source_legal_dong_code, 5)
        AND c.region_code IN ('seoul', 'gyeonggi') AND r.is_active
        AND s.legal_dong_code = ANY(z.dong_codes)
        AND ST_Contains(z.polygon, s.location)
        AND ST_Covers(COALESCE(z.display_polygon, z.polygon), s.location)
        AND (SELECT count(*) FROM zone other WHERE ST_Covers(other.polygon, s.location)) = 1,
        false
    );
    IF invalid_ids IS NOT NULL THEN
        RAISE EXCEPTION '좌표·법정동·권역을 확인할 수 없는 단지: %', invalid_ids;
    END IF;

    SELECT array_agg(c.id ORDER BY c.id) INTO invalid_ids
    FROM complex c JOIN recovery_point s ON c.id = s.id
    WHERE (c.zone_id IS NOT NULL AND c.zone_id <> s.zone_id)
        OR (c.legal_dong_code IS NOT NULL
            AND c.legal_dong_code NOT IN (s.legal_dong_code, s.source_legal_dong_code))
        OR (c.sale_type IS NOT NULL AND c.sale_type NOT IN ('분양', '혼합'))
        OR (regexp_replace(c.name, '[[:space:]]', '', 'g') <>
            regexp_replace(s.name, '[[:space:]]', '', 'g') AND
            (c.address_road IS NULL OR c.address_road IS DISTINCT FROM s.address_road))
        OR (c.zone_id IS NOT NULL AND c.location IS NOT NULL AND NOT EXISTS (
            SELECT 1 FROM zone z
            WHERE z.id = s.zone_id AND ST_Contains(z.polygon, c.location)
                AND ST_Covers(COALESCE(z.display_polygon, z.polygon), c.location)
        ));
    IF invalid_ids IS NOT NULL THEN
        RAISE EXCEPTION '검토한 원본과 다른 단지 정보가 저장돼 있습니다: %', invalid_ids;
    END IF;

    -- 두 코드는 같은 주소·승인일·세대수의 다른 K-apt 등록이다.
    IF EXISTS (SELECT 1 FROM complex
               WHERE id IN ('A13973202', 'A13613001') AND zone_id IS NOT NULL) THEN
        RAISE EXCEPTION '같은 단지의 K-apt 코드가 이미 지도에 연결돼 있습니다.';
    END IF;

    IF EXISTS (SELECT 1 FROM recovery_identity i JOIN recovery_point s ON s.id = i.complex_id
               WHERE i.district_code <> left(s.legal_dong_code, 5))
        OR EXISTS (SELECT 1 FROM recovery_identity GROUP BY apt_seq
                   HAVING count(DISTINCT complex_id) <> 1)
        OR EXISTS (SELECT 1 FROM recovery_right t JOIN recovery_point s ON s.id = t.complex_id
                   WHERE t.zone_id <> s.zone_id OR t.district_code <> left(s.legal_dong_code, 5)
                       OR to_char(t.deal_date, 'YYYYMM') <> t.deal_year_month) THEN
        RAISE EXCEPTION '거래 원본 식별자와 단지·권역의 대응이 올바르지 않습니다.';
    END IF;
END
$verify$;

INSERT INTO complex (id, zone_id, legal_dong_code, name, address_jibun, address_road,
                     location, households, building_count, approval_date, sale_type)
SELECT id, zone_id, legal_dong_code, name, address_jibun, address_road,
       location, households, building_count, approval_date, sale_type
FROM recovery_point ORDER BY id
ON CONFLICT (id) DO UPDATE
SET zone_id = EXCLUDED.zone_id, legal_dong_code = EXCLUDED.legal_dong_code,
    address_jibun = EXCLUDED.address_jibun,
    address_road = COALESCE(EXCLUDED.address_road, complex.address_road),
    location = EXCLUDED.location, households = EXCLUDED.households,
    building_count = COALESCE(EXCLUDED.building_count, complex.building_count),
    approval_date = COALESCE(EXCLUDED.approval_date, complex.approval_date),
    sale_type = EXCLUDED.sale_type
WHERE complex.zone_id IS NULL OR complex.location IS NULL
   OR complex.legal_dong_code IS DISTINCT FROM EXCLUDED.legal_dong_code;

-- 이미 다른 단지·권역으로 연결된 원본 식별 조합은 통째로 보류한다.
CREATE TEMP TABLE recovery_trade_target ON COMMIT DROP AS
SELECT i.*, s.zone_id
FROM recovery_identity i
JOIN recovery_complex s ON s.id = i.complex_id
WHERE NOT EXISTS (
    SELECT 1 FROM apartment_trade t
    WHERE (t.district_code, t.legal_dong_name, t.raw_apartment_name, t.lot_number, t.build_year)
        = (i.district_code, i.legal_dong_name, i.raw_apartment_name, i.lot_number, i.build_year)
      AND ((t.complex_id IS NOT NULL AND t.complex_id <> i.complex_id)
           OR (t.zone_id IS NOT NULL AND t.zone_id <> s.zone_id))
);

INSERT INTO apartment_trade (complex_id, zone_id, district_code, legal_dong_name,
        raw_apartment_name, lot_number, build_year, deal_date, deal_amount, exclusive_area,
        floor, dealing_type, is_canceled, cancellation_date, registration_date)
SELECT k.complex_id, k.zone_id, t.*
FROM recovery_recent_sale t
JOIN recovery_trade_target k USING (district_code, legal_dong_name, raw_apartment_name, lot_number, build_year)
WHERE NOT EXISTS (
    SELECT 1 FROM apartment_trade existing
    WHERE (existing.district_code, existing.legal_dong_name, existing.raw_apartment_name,
           existing.deal_date, existing.exclusive_area, existing.deal_amount, existing.is_canceled)
        = (t.district_code, t.legal_dong_name, t.raw_apartment_name,
           t.deal_date, t.exclusive_area, t.deal_amount, t.is_canceled)
      AND existing.floor IS NOT DISTINCT FROM t.floor
) AND NOT EXISTS (
    SELECT 1 FROM apartment_trade_conflict x
    WHERE x.review_status = 'OPEN'
      AND (x.district_code, x.legal_dong_name, x.raw_apartment_name, x.deal_date)
        = (t.district_code, t.legal_dong_name, t.raw_apartment_name, t.deal_date)
      AND (x.deal_amount, x.exclusive_area, x.floor)
        IS NOT DISTINCT FROM (t.deal_amount, t.exclusive_area, t.floor)
);

UPDATE apartment_trade t
SET complex_id = k.complex_id, zone_id = k.zone_id
FROM recovery_trade_target k
WHERE (t.district_code, t.legal_dong_name, t.raw_apartment_name, t.lot_number, t.build_year)
    = (k.district_code, k.legal_dong_name, k.raw_apartment_name, k.lot_number, k.build_year)
  AND (t.complex_id IS NULL OR t.zone_id IS NULL)
  AND NOT EXISTS (
    SELECT 1 FROM apartment_trade_conflict x
    WHERE x.review_status = 'OPEN' AND x.existing_trade_id = t.id
)
  AND NOT EXISTS (
    SELECT 1 FROM apartment_trade_conflict x
    WHERE x.review_status = 'OPEN'
      AND (x.district_code, x.legal_dong_name, x.raw_apartment_name, x.deal_date)
        = (t.district_code, t.legal_dong_name, t.raw_apartment_name, t.deal_date)
      AND (x.deal_amount, x.exclusive_area, x.floor)
        IS NOT DISTINCT FROM (t.deal_amount, t.exclusive_area, t.floor)
);

INSERT INTO apartment_presale_trade (complex_id, zone_id, district_code, deal_year_month,
        source_ordinal, deal_date, deal_amount, exclusive_area, floor, legal_dong_name,
        raw_apartment_name, lot_number, ownership_gbn, is_canceled, cancellation_date)
SELECT * FROM recovery_right r
WHERE NOT EXISTS (
    SELECT 1 FROM apartment_presale_trade t
    WHERE (t.complex_id, t.district_code, t.deal_year_month, t.source_ordinal)
        = (r.complex_id, r.district_code, r.deal_year_month, r.source_ordinal)
);

DO $verify$
BEGIN
    IF EXISTS (
        SELECT 1 FROM recovery_point s LEFT JOIN complex c ON c.id = s.id
        WHERE c.location IS NULL OR c.zone_id IS DISTINCT FROM s.zone_id
            OR c.legal_dong_code IS DISTINCT FROM s.legal_dong_code
    ) THEN
        RAISE EXCEPTION '일부 단지의 위치를 저장하지 못했습니다.';
    END IF;
    IF EXISTS (
        SELECT * FROM recovery_right
        EXCEPT
        SELECT t.complex_id, t.zone_id, t.district_code, t.deal_year_month,
               t.source_ordinal, t.deal_date, t.deal_amount, t.exclusive_area, t.floor,
               t.legal_dong_name, t.raw_apartment_name, t.lot_number,
               t.ownership_gbn, t.is_canceled, t.cancellation_date
        FROM apartment_presale_trade t
        JOIN recovery_right r USING (complex_id, district_code, deal_year_month, source_ordinal)
    ) THEN
        RAISE EXCEPTION '기존 권리 거래와 검토한 원본의 내용이 다릅니다.';
    END IF;
END
$verify$;

SELECT left(legal_dong_code, 2) AS region_prefix, count(*) AS complex_count,
       count(DISTINCT zone_id) AS zone_count
FROM recovery_complex GROUP BY 1 ORDER BY 1;

SELECT i.complex_id, i.district_code, i.legal_dong_name, i.raw_apartment_name,
       i.lot_number, i.build_year
FROM recovery_identity i
EXCEPT
SELECT k.complex_id, k.district_code, k.legal_dong_name, k.raw_apartment_name,
       k.lot_number, k.build_year
FROM recovery_trade_target k;

SELECT '일반 매매' AS source, count(*)
FROM apartment_trade JOIN recovery_complex ON complex_id = recovery_complex.id
UNION ALL
SELECT '분양권·입주권', count(*) FROM recovery_right;
/* COMMIT_OR_ROLLBACK */
