
BEGIN;

-- 1. Import 34 provinces
INSERT INTO province (
    id,
    code,
    name
)
SELECT
    p.code::bigint,
    p.code,
    p.full_name
FROM vietnamese_administrative_units.public.provinces p
ON CONFLICT (id) DO UPDATE
SET
    code = EXCLUDED.code,
    name = EXCLUDED.name,
    updated_at = NOW();


-- 2. Import 3,321 wards
INSERT INTO ward_catalog (
    id,
    province_id,
    zone_id,
    code,
    name,
    is_active
)
SELECT
    w.code::bigint,
    p.id,
    NULL,
    w.code,
    w.full_name,
    TRUE
FROM vietnamese_administrative_units.public.wards w
JOIN province p
    ON p.code = w.province_code
ON CONFLICT (id) DO UPDATE
SET
    province_id = EXCLUDED.province_id,
    code = EXCLUDED.code,
    name = EXCLUDED.name,
    is_active = TRUE,
    updated_at = NOW();

COMMIT;
