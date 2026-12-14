UPDATE province
SET code = LPAD(code, 2, '0')
WHERE LENGTH(code) = 1;

BEGIN;

-- =====================================================
-- 1. CREATE PRICING ZONES
-- =====================================================

INSERT INTO pricing_zone (id, code, name)
VALUES
    (1, 'NORTH', 'Miền Bắc'),
    (2, 'NORTH_CENTRAL', 'Bắc Trung Bộ'),
    (3, 'SOUTH_CENTRAL', 'Nam Trung Bộ'),
    (4, 'CENTRAL_HIGHLANDS', 'Tây Nguyên'),
    (5, 'SOUTHEAST', 'Đông Nam Bộ'),
    (6, 'MEKONG', 'Đồng bằng sông Cửu Long');

-- =====================================================
-- 2. MAP PROVINCES TO PRICING ZONES
-- =====================================================

WITH province_zone (province_code, zone_id) AS (
    VALUES
        -- NORTH
        ('01', 1), ('04', 1), ('08', 1),
        ('11', 1), ('12', 1), ('14', 1),
        ('15', 1), ('19', 1), ('20', 1),
        ('22', 1), ('24', 1), ('25', 1),
        ('31', 1), ('33', 1), ('37', 1),

        -- NORTH CENTRAL
        ('38', 2), ('40', 2), ('42', 2),
        ('44', 2), ('46', 2),

        -- SOUTH CENTRAL
        ('48', 3), ('51', 3), ('56', 3),

        -- CENTRAL HIGHLANDS
        ('52', 4), ('66', 4), ('68', 4),

        -- SOUTHEAST
        ('75', 5), ('79', 5), ('80', 5),

        -- MEKONG
        ('82', 6), ('86', 6), ('91', 6),
        ('92', 6), ('96', 6)
)
UPDATE ward_catalog w
SET
    zone_id = pz.zone_id,
    updated_at = now()
FROM province p
JOIN province_zone pz
    ON pz.province_code = p.code
WHERE w.province_id = p.id;

-- =====================================================
-- 3. VALIDATE SEED DATA
-- =====================================================

DO $$
DECLARE
    zone_count integer;
    ward_count integer;
    unmapped_count integer;
    invalid_zone_count integer;
BEGIN
    SELECT COUNT(*) INTO zone_count
    FROM pricing_zone;

    SELECT COUNT(*) INTO ward_count
    FROM ward_catalog;

    SELECT COUNT(*) INTO unmapped_count
    FROM ward_catalog
    WHERE zone_id IS NULL;

    SELECT COUNT(*) INTO invalid_zone_count
    FROM ward_catalog w
    LEFT JOIN pricing_zone pz ON pz.id = w.zone_id
    WHERE pz.id IS NULL;

    IF zone_count <> 6 THEN
        RAISE EXCEPTION
            'Expected 6 pricing zones, found %', zone_count;
    END IF;

    IF ward_count <> 3321 THEN
        RAISE EXCEPTION
            'Expected 3321 wards, found %', ward_count;
    END IF;

    IF unmapped_count > 0 THEN
        RAISE EXCEPTION
            'Found % wards without pricing zone', unmapped_count;
    END IF;

    IF invalid_zone_count > 0 THEN
        RAISE EXCEPTION
            'Found % wards referencing invalid pricing zones',
            invalid_zone_count;
    END IF;
END $$;

COMMIT;
