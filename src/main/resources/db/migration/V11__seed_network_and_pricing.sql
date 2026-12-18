-- =====================================================================
-- V11__seed_network_and_pricing.sql
-- Seed: Pricing zones, hubs, network v1, transit routes, service areas,
--       price tables, price rates & surcharges
-- =====================================================================

BEGIN;

-- 1. Pricing zones & ward mapping
INSERT INTO pricing_zone (id, code, name)
VALUES
    (1, 'NORTH', 'Miền Bắc'),
    (2, 'NORTH_CENTRAL', 'Bắc Trung Bộ'),
    (3, 'SOUTH_CENTRAL', 'Nam Trung Bộ'),
    (4, 'CENTRAL_HIGHLANDS', 'Tây Nguyên'),
    (5, 'SOUTHEAST', 'Đông Nam Bộ'),
    (6, 'MEKONG', 'Đồng bằng sông Cửu Long');

WITH province_zone (province_code, zone_id) AS (
    VALUES
        ('01', 1), ('04', 1), ('08', 1), ('11', 1), ('12', 1),
        ('14', 1), ('15', 1), ('19', 1), ('20', 1), ('22', 1),
        ('24', 1), ('25', 1), ('31', 1), ('33', 1), ('37', 1),
        ('38', 2), ('40', 2), ('42', 2), ('44', 2), ('46', 2),
        ('48', 3), ('51', 3), ('56', 3),
        ('52', 4), ('66', 4), ('68', 4),
        ('75', 5), ('79', 5), ('80', 5),
        ('82', 6), ('86', 6), ('91', 6), ('92', 6), ('96', 6)
)
UPDATE ward_catalog w
SET zone_id = pz.zone_id, updated_at = now()
FROM province p
JOIN province_zone pz ON pz.province_code = p.code
WHERE w.province_id = p.id;

-- 2. Hubs
INSERT INTO hub (id, province_id, code, name, hub_type, address_line, phone, working_hours, is_active)
VALUES
    (1, 92, 'HUB-CT-01',  'Kargo Can Tho Pickup Hub',        'PICKUP',   'Dia chi demo - Khu vuc trung tam Can Tho',             '0292000001', '07:00-20:00', TRUE),
    (2, 92, 'HUB-CT-02',  'Kargo Can Tho Transit Hub',       'TRANSIT',  'Dia chi demo - Khu vuc khai thac trung chuyen Can Tho', '0292000002', '00:00-23:59', TRUE),
    (3, 79, 'HUB-HCM-01', 'Kargo Ho Chi Minh Transit Hub',   'TRANSIT',  'Dia chi demo - Khu vuc trung tam TP Ho Chi Minh',      '0280000001', '00:00-23:59', TRUE),
    (4, 1,  'HUB-HN-01',  'Kargo Ha Noi Transit Hub',        'TRANSIT',  'Dia chi demo - Khu vuc trung tam Ha Noi',              '0240000001', '00:00-23:59', TRUE),
    (5, 48, 'HUB-DN-01',  'Kargo Da Nang Transit Hub',       'TRANSIT',  'Dia chi demo - Khu vuc trung tam Da Nang',             '0236000001', '00:00-23:59', TRUE),
    (6, 91, 'HUB-AG-01',  'Kargo An Giang Delivery Hub',     'DELIVERY', 'Dia chi demo - Khu vuc trung tam An Giang',            '0296000001', '07:00-20:00', TRUE),
    (7, 68, 'HUB-DL-01',  'Kargo Lam Dong Delivery Hub',     'DELIVERY', 'Dia chi demo - Khu vuc trung tam Lam Dong',            '0263000001', '07:00-20:00', TRUE),
    (8, 31, 'HUB-HP-01',  'Kargo Hai Phong Delivery Hub',    'DELIVERY', 'Dia chi demo - Khu vuc trung tam Hai Phong',           '0225000001', '07:00-20:00', TRUE);

-- 3. Network Version 1
INSERT INTO network_version (id, version_no, effective_from, status, published_by, published_at)
VALUES (1, 1, DATE '2026-12-08', 'PUBLISHED', NULL, now());

-- 4. Transit routes (12 directed ROAD routes)
WITH route_pairs (from_hub_id, to_hub_id, distance_km, est_minutes, transport_mode) AS (
    VALUES
        (1::bigint, 2::bigint,  15.00::numeric,  30, 'ROAD'::transport_mode),
        (2::bigint, 3::bigint, 170.00::numeric, 240, 'ROAD'::transport_mode),
        (2::bigint, 6::bigint, 110.00::numeric, 150, 'ROAD'::transport_mode),
        (3::bigint, 7::bigint, 300.00::numeric, 420, 'ROAD'::transport_mode),
        (3::bigint, 5::bigint, 850.00::numeric, 900, 'ROAD'::transport_mode),
        (5::bigint, 4::bigint, 760.00::numeric, 840, 'ROAD'::transport_mode),
        (4::bigint, 8::bigint, 120.00::numeric, 120, 'ROAD'::transport_mode)
),
directed_routes AS (
    SELECT from_hub_id, to_hub_id, distance_km, est_minutes, transport_mode FROM route_pairs
    UNION ALL
    SELECT to_hub_id, from_hub_id, distance_km, est_minutes, transport_mode FROM route_pairs
),
numbered_routes AS (
    SELECT ROW_NUMBER() OVER (ORDER BY from_hub_id, to_hub_id, transport_mode) AS id,
           from_hub_id, to_hub_id, distance_km, est_minutes, transport_mode
    FROM directed_routes
)
INSERT INTO transit_route (id, network_version_id, from_hub_id, to_hub_id, distance_km, est_minutes, transport_mode, is_active)
SELECT id, 1, from_hub_id, to_hub_id, distance_km, est_minutes, transport_mode, TRUE
FROM numbered_routes;

-- 5. Service areas (3,321 wards mapped to hubs)
WITH province_hub (province_id, hub_id) AS (
    VALUES
        (1::bigint, 4::bigint), (4, 4), (8, 4), (11, 4), (12, 4), (14, 4), (15, 4),
        (19, 4), (20, 4), (22, 4), (24, 4), (25, 4), (33, 4), (37, 4),
        (31, 8),
        (38, 5), (40, 5), (42, 5), (44, 5), (46, 5), (48, 5), (51, 5), (56, 5),
        (52, 7), (66, 7), (68, 7),
        (75, 3), (79, 3), (80, 3),
        (82, 2), (86, 2), (92, 2), (96, 2),
        (91, 6)
),
numbered_wards AS (
    SELECT ROW_NUMBER() OVER (ORDER BY w.id) AS id, w.id AS ward_id, ph.hub_id
    FROM ward_catalog w
    JOIN province_hub ph ON ph.province_id = w.province_id
)
INSERT INTO service_area (id, network_version_id, ward_id, hub_id)
SELECT id, 1, ward_id, hub_id
FROM numbered_wards;

-- 6. Price tables, rates & surcharges
SELECT set_config('app.bypass_price_guard', 'true', true);

INSERT INTO price_table (id, code, name, status, effective_from, effective_to, volumetric_divisor, is_public)
VALUES
    (1, 'PT-2026-STD', 'Bảng giá chuẩn toàn quốc 2026',      'ACTIVE', DATE '2026-01-01', NULL, 5000, TRUE),
    (2, 'PT-2026-VIP', 'Bảng giá doanh nghiệp ưu đãi 2026', 'ACTIVE', DATE '2026-01-01', NULL, 6000, FALSE);

WITH weight_brackets (weight_from_kg, weight_to_kg, weight_mult, extra_per_kg) AS (
    VALUES
        (0.000::numeric(8,3),  2.000::numeric(8,3),   1.00::numeric, NULL::numeric(18,2)),
        (2.000::numeric(8,3),  5.000::numeric(8,3),   1.60::numeric, 3500.00::numeric(18,2)),
        (5.000::numeric(8,3),  20.000::numeric(8,3),  2.80::numeric, 3000.00::numeric(18,2)),
        (20.000::numeric(8,3), 100.000::numeric(8,3), 5.50::numeric, 2500.00::numeric(18,2))
),
services (service_type, svc_mult) AS (
    VALUES
        ('STANDARD'::service_type, 1.00::numeric),
        ('EXPRESS'::service_type,  1.45::numeric)
),
tables (price_table_id, table_mult) AS (
    VALUES
        (1::bigint, 1.00::numeric),
        (2::bigint, 0.90::numeric)
),
generated_rates AS (
    SELECT
        t.price_table_id,
        fz.id AS from_zone_id,
        tz.id AS to_zone_id,
        s.service_type,
        wb.weight_from_kg,
        wb.weight_to_kg,
        ROUND(
            (CASE
                WHEN fz.id = tz.id THEN 18000
                WHEN ABS(fz.id - tz.id) <= 2 THEN 26000
                ELSE 35000
            END) * wb.weight_mult * s.svc_mult * t.table_mult,
            -2
        )::numeric(18,2) AS base_price,
        CASE
            WHEN wb.extra_per_kg IS NULL THEN NULL
            ELSE ROUND(wb.extra_per_kg * s.svc_mult * t.table_mult, -2)::numeric(18,2)
        END AS extra_price_per_kg
    FROM tables t
    CROSS JOIN pricing_zone fz
    CROSS JOIN pricing_zone tz
    CROSS JOIN services s
    CROSS JOIN weight_brackets wb
)
INSERT INTO price_rate (id, price_table_id, from_zone_id, to_zone_id, service_type, weight_from_kg, weight_to_kg, base_price, extra_price_per_kg)
SELECT ROW_NUMBER() OVER (ORDER BY price_table_id, from_zone_id, to_zone_id, service_type, weight_from_kg),
       price_table_id, from_zone_id, to_zone_id, service_type, weight_from_kg, weight_to_kg, base_price, extra_price_per_kg
FROM generated_rates;

INSERT INTO surcharge (id, price_table_id, code, name, calc_type, value, condition_type, is_active)
VALUES
    (1, 1, 'FUEL',        'Phụ phí xăng dầu',        'PERCENT', 8.0000,     'ALL',    TRUE),
    (2, 1, 'COD_FEE',     'Phí thu hộ COD',          'PERCENT', 1.5000,     'COD',    TRUE),
    (3, 1, 'REMOTE_AREA', 'Phụ phí vùng sâu vùng xa', 'FIXED',   15000.0000, 'REMOTE', TRUE),
    (4, 1, 'BULKY',       'Phụ phí hàng cồng kềnh',   'FIXED',   25000.0000, 'BULKY',  TRUE),
    (5, 2, 'FUEL',        'Phụ phí xăng dầu',        'PERCENT', 5.0000,     'ALL',    TRUE),
    (6, 2, 'COD_FEE',     'Phí thu hộ COD',          'PERCENT', 1.0000,     'COD',    TRUE),
    (7, 2, 'REMOTE_AREA', 'Phụ phí vùng sâu vùng xa', 'FIXED',   12000.0000, 'REMOTE', TRUE),
    (8, 2, 'BULKY',       'Phụ phí hàng cồng kềnh',   'FIXED',   20000.0000, 'BULKY',  TRUE);

SELECT set_config('app.bypass_price_guard', 'false', true);

-- 7. Validate
DO $$
BEGIN
    IF (SELECT COUNT(*) FROM ward_catalog WHERE zone_id IS NOT NULL) <> 3321 THEN
        RAISE EXCEPTION 'Expected 3321 wards mapped to pricing zones';
    END IF;
    IF (SELECT COUNT(*) FROM service_area WHERE network_version_id = 1) <> 3321 THEN
        RAISE EXCEPTION 'Expected 3321 service areas';
    END IF;
    IF (SELECT COUNT(*) FROM price_rate) <> 576 THEN
        RAISE EXCEPTION 'Expected 576 price rates';
    END IF;
END $$;

COMMIT;

