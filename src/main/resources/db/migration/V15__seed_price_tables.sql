BEGIN;

-- =====================================================
-- 1. PRICE TABLES
-- =====================================================
INSERT INTO price_table (
    id,
    code,
    name,
    status,
    effective_from,
    effective_to,
    volumetric_divisor
)
VALUES
    (1, 'PT-2026-STD', 'Bảng giá chuẩn toàn quốc 2026', 'ACTIVE', DATE '2026-01-01', NULL, 5000),
    (2, 'PT-2026-VIP', 'Bảng giá doanh nghiệp ưu đãi 2026', 'ACTIVE', DATE '2026-01-01', NULL, 6000);

-- =====================================================
-- 2. PRICE RATES (all 6x6 zone pairs x 2 services x 4 weight brackets)
-- =====================================================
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
INSERT INTO price_rate (
    id,
    price_table_id,
    from_zone_id,
    to_zone_id,
    service_type,
    weight_from_kg,
    weight_to_kg,
    base_price,
    extra_price_per_kg
)
SELECT
    ROW_NUMBER() OVER (
        ORDER BY price_table_id, from_zone_id, to_zone_id, service_type, weight_from_kg
    ) AS id,
    price_table_id,
    from_zone_id,
    to_zone_id,
    service_type,
    weight_from_kg,
    weight_to_kg,
    base_price,
    extra_price_per_kg
FROM generated_rates;

-- =====================================================
-- 3. SURCHARGES
-- =====================================================
INSERT INTO surcharge (
    id,
    price_table_id,
    code,
    name,
    calc_type,
    value,
    condition_type,
    is_active
)
VALUES
    (1, 1, 'FUEL',        'Phụ phí xăng dầu',        'PERCENT', 0.0800, 'ALL',    TRUE),
    (2, 1, 'COD_FEE',     'Phí thu hộ COD',          'PERCENT', 0.0150, 'COD',    TRUE),
    (3, 1, 'REMOTE_AREA', 'Phụ phí vùng sâu vùng xa', 'FIXED',   15000.0000, 'REMOTE', TRUE),
    (4, 1, 'BULKY',       'Phụ phí hàng cồng kềnh',   'FIXED',   25000.0000, 'BULKY',  TRUE),
    (5, 2, 'FUEL',        'Phụ phí xăng dầu',        'PERCENT', 0.0500, 'ALL',    TRUE),
    (6, 2, 'COD_FEE',     'Phí thu hộ COD',          'PERCENT', 0.0100, 'COD',    TRUE),
    (7, 2, 'REMOTE_AREA', 'Phụ phí vùng sâu vùng xa', 'FIXED',   12000.0000, 'REMOTE', TRUE),
    (8, 2, 'BULKY',       'Phụ phí hàng cồng kềnh',   'FIXED',   20000.0000, 'BULKY',  TRUE);

-- =====================================================
-- 4. VALIDATE SEED DATA
-- =====================================================
DO $$
DECLARE
    pt_count integer;
    pr_count integer;
    sc_count integer;
BEGIN
    SELECT COUNT(*) INTO pt_count FROM price_table;
    SELECT COUNT(*) INTO pr_count FROM price_rate;
    SELECT COUNT(*) INTO sc_count FROM surcharge;

    IF pt_count <> 2 THEN
        RAISE EXCEPTION 'Expected 2 price tables, found %', pt_count;
    END IF;

    IF pr_count <> 576 THEN
        RAISE EXCEPTION 'Expected 576 price rates, found %', pr_count;
    END IF;

    IF sc_count <> 8 THEN
        RAISE EXCEPTION 'Expected 8 surcharges, found %', sc_count;
    END IF;
END $$;

COMMIT;
