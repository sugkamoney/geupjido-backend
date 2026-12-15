-- 전용 E2E DB에만 넣는 공개 가능한 가상 데이터다.
DO $$
BEGIN
    IF current_database() <> 'geupjido_e2e' THEN
        RAISE EXCEPTION '월드컵 E2E 시드는 geupjido_e2e DB에서만 사용할 수 있습니다.';
    END IF;
END
$$;

INSERT INTO region (code, name, is_active, display_order)
VALUES ('seoul', '서울', TRUE, 0),
       ('gyeonggi', '경기', TRUE, 1)
ON CONFLICT (code) DO NOTHING;

INSERT INTO city (id, region_code, name, polygon, center)
VALUES
    ('1199900000', 'seoul', '검증서울구',
     ST_Multi(ST_MakeEnvelope(126.9, 37.4, 127.3, 37.8, 4326)),
     ST_SetSRID(ST_MakePoint(127.1, 37.6), 4326)),
    ('4199900000', 'gyeonggi', '검증경기시',
     ST_Multi(ST_MakeEnvelope(127.3, 37.4, 127.7, 37.8, 4326)),
     ST_SetSRID(ST_MakePoint(127.5, 37.6), 4326))
ON CONFLICT (id) DO NOTHING;

-- 처음 네 권역은 각각 활성 단지 5곳과 2.0~2.2의 초기 급지를 가진다.
-- 마지막 두 권역은 시작 불가 사례다. 제한 권역만 시작 가능한 권역과 인접한다.
INSERT INTO zone (id, city_id, name, dong_codes, polygon, center, tier, initial_tier)
VALUES
    ('e2e-seoul-a', '1199900000', '검증가', ARRAY['1199900000'],
     ST_Multi(ST_MakeEnvelope(127.00, 37.50, 127.04, 37.54, 4326)),
     ST_SetSRID(ST_MakePoint(127.02, 37.52), 4326), 2.0, 2.0),
    ('e2e-seoul-b', '1199900000', '검증나', ARRAY['1199900000'],
     ST_Multi(ST_MakeEnvelope(127.05, 37.50, 127.09, 37.54, 4326)),
     ST_SetSRID(ST_MakePoint(127.07, 37.52), 4326), 2.1, 2.1),
    ('e2e-seoul-c', '1199900000', '검증다', ARRAY['1199900000'],
     ST_Multi(ST_MakeEnvelope(127.10, 37.50, 127.14, 37.54, 4326)),
     ST_SetSRID(ST_MakePoint(127.12, 37.52), 4326), 2.2, 2.2),
    ('e2e-gyeonggi-a', '4199900000', '검증라', ARRAY['4199900000'],
     ST_Multi(ST_MakeEnvelope(127.33, 37.50, 127.37, 37.54, 4326)),
     ST_SetSRID(ST_MakePoint(127.35, 37.52), 4326), 2.2, 2.2),
    ('e2e-seoul-limited', '1199900000', '검증미달', ARRAY['1199900000'],
     ST_Multi(ST_MakeEnvelope(127.15, 37.50, 127.19, 37.54, 4326)),
     ST_SetSRID(ST_MakePoint(127.17, 37.52), 4326), 3.0, 3.0),
    ('e2e-seoul-isolated', '1199900000', '검증고립', ARRAY['1199900000'],
     ST_Multi(ST_MakeEnvelope(127.20, 37.50, 127.24, 37.54, 4326)),
     ST_SetSRID(ST_MakePoint(127.22, 37.52), 4326), NULL, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO zone_adjacency (zone_id, adjacent_zone_id, source)
VALUES ('e2e-seoul-a', 'e2e-seoul-limited', 'manual')
ON CONFLICT (zone_id, adjacent_zone_id) DO NOTHING;

WITH seed_zone (zone_id, label, longitude, latitude, first_year,
                first_households, first_price, complex_count) AS (
    VALUES
        ('e2e-seoul-a', '검증가', 127.02, 37.52, 1999, 700, 60000, 5),
        ('e2e-seoul-b', '검증나', 127.07, 37.52, 2000, 750, 63000, 5),
        ('e2e-seoul-c', '검증다', 127.12, 37.52, 2001, 800, 66000, 5),
        ('e2e-gyeonggi-a', '검증라', 127.35, 37.52, 2002, 850, 69000, 5),
        ('e2e-seoul-limited', '검증미달', 127.17, 37.52, 2003, 650, 50000, 2)
)
INSERT INTO complex (
    id, zone_id, name, address_jibun, location, households, approval_date,
    price, representative_area, last_deal_date, price_source, is_active
)
SELECT
    seed.zone_id || '-' || LPAD(number::text, 2, '0'),
    seed.zone_id,
    seed.label || ' 단지 ' || number,
    '검증 전용 주소 ' || seed.zone_id || ' ' || number,
    ST_SetSRID(ST_MakePoint(seed.longitude::double precision + number * 0.001,
                            seed.latitude::double precision + number * 0.001), 4326),
    seed.first_households + (number - 1) * 250,
    MAKE_DATE(seed.first_year + (number - 1) * 3, 1, 1),
    seed.first_price + (number - 1) * 6000,
    84.00,
    DATE '2026-11-01' + number,
    'APARTMENT_SALE',
    TRUE
FROM seed_zone seed
CROSS JOIN LATERAL generate_series(1, seed.complex_count) AS generated(number)
ON CONFLICT (id) DO NOTHING;

-- 카드에 표시하는 대표 거래값과 대응하는 가상 원본 거래도 보존한다.
INSERT INTO apartment_trade (
    complex_id, zone_id, deal_date, deal_amount, exclusive_area, floor,
    build_year, district_code, legal_dong_name, raw_apartment_name,
    lot_number, is_canceled
)
SELECT
    c.id, c.zone_id, c.last_deal_date, c.price, c.representative_area, 10,
    EXTRACT(YEAR FROM c.approval_date)::smallint,
    CASE WHEN c.zone_id LIKE 'e2e-gyeonggi-%' THEN '41999' ELSE '11999' END,
    '검증동', c.name, '1-1', FALSE
FROM complex c
WHERE c.id LIKE 'e2e-%' AND c.price IS NOT NULL
ON CONFLICT DO NOTHING;
