
BEGIN;

-- =====================================================
-- 1. PRE-SEED VALIDATION
-- =====================================================

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM service_area) THEN
        RAISE EXCEPTION
            'service_area is not empty. Abort seed.';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM network_version
        WHERE id = 1
          AND status = 'PUBLISHED'
    ) THEN
        RAISE EXCEPTION
            'Published network version V1 not found.';
    END IF;

    IF (SELECT COUNT(*) FROM ward_catalog) <> 3321 THEN
        RAISE EXCEPTION
            'Expected 3321 wards in ward_catalog.';
    END IF;
END $$;

-- =====================================================
-- 2. MAP PROVINCES TO SERVICE HUBS
-- =====================================================

WITH province_hub (province_id, hub_id) AS (
    VALUES
        -- HUB-HN-01: Northern region
        (1::bigint, 4::bigint),
        (4, 4),
        (8, 4),
        (11, 4),
        (12, 4),
        (14, 4),
        (15, 4),
        (19, 4),
        (20, 4),
        (22, 4),
        (24, 4),
        (25, 4),
        (33, 4),
        (37, 4),

        -- HUB-HP-01: Hai Phong
        (31, 8),

        -- HUB-DN-01: Central region
        (38, 5),
        (40, 5),
        (42, 5),
        (44, 5),
        (46, 5),
        (48, 5),
        (51, 5),
        (56, 5),

        -- HUB-DL-01: Central Highlands
        (52, 7),
        (66, 7),
        (68, 7),

        -- HUB-HCM-01: Southeast
        (75, 3),
        (79, 3),
        (80, 3),

        -- HUB-CT-02: Mekong region
        (82, 2),
        (86, 2),
        (92, 2),
        (96, 2),

        -- HUB-AG-01: An Giang
        (91, 6)
),
mapped_wards AS (
    SELECT
        w.id AS ward_id,
        ph.hub_id
    FROM ward_catalog w
    JOIN province_hub ph
        ON ph.province_id = w.province_id
),
numbered_wards AS (
    SELECT
        ROW_NUMBER() OVER (
            ORDER BY ward_id
        ) AS id,
        ward_id,
        hub_id
    FROM mapped_wards
)
INSERT INTO service_area (
    id,
    network_version_id,
    ward_id,
    hub_id
)
SELECT
    id,
    1,
    ward_id,
    hub_id
FROM numbered_wards;

-- =====================================================
-- 3. VALIDATE SERVICE AREAS
-- =====================================================

DO $$
DECLARE
    total_areas integer;
    distinct_wards integer;
    invalid_hubs integer;
    invalid_wards integer;
BEGIN
    SELECT COUNT(*)
    INTO total_areas
    FROM service_area
    WHERE network_version_id = 1;

    SELECT COUNT(DISTINCT ward_id)
    INTO distinct_wards
    FROM service_area
    WHERE network_version_id = 1;

    SELECT COUNT(*)
    INTO invalid_hubs
    FROM service_area sa
    LEFT JOIN hub h ON h.id = sa.hub_id
    WHERE sa.network_version_id = 1
      AND h.id IS NULL;

    SELECT COUNT(*)
    INTO invalid_wards
    FROM ward_catalog w
    LEFT JOIN service_area sa
        ON sa.ward_id = w.id
        AND sa.network_version_id = 1
    WHERE sa.id IS NULL;

    IF total_areas <> 3321 THEN
        RAISE EXCEPTION
            'Expected 3321 service areas, found %',
            total_areas;
    END IF;

    IF distinct_wards <> 3321 THEN
        RAISE EXCEPTION
            'Expected 3321 distinct wards, found %',
            distinct_wards;
    END IF;

    IF invalid_hubs > 0 THEN
        RAISE EXCEPTION
            'Found % service areas with invalid hubs',
            invalid_hubs;
    END IF;

    IF invalid_wards > 0 THEN
        RAISE EXCEPTION
            'Found % wards without service area',
            invalid_wards;
    END IF;
END $$;

-- =====================================================
-- 4. VALIDATE DISTRIBUTION BY HUB
-- =====================================================

DO $$
DECLARE
    actual_count integer;
    expected_count integer;
    current_hub_id bigint;
BEGIN
    FOR current_hub_id, expected_count IN
        SELECT *
        FROM (
            VALUES
                (4::bigint, 1254),
                (8::bigint, 114),
                (5::bigint, 738),
                (7::bigint, 361),
                (3::bigint, 359),
                (2::bigint, 393),
                (6::bigint, 102)
        ) AS expected(hub_id, ward_count)
    LOOP
        SELECT COUNT(*)
        INTO actual_count
        FROM service_area
        WHERE network_version_id = 1
          AND hub_id = current_hub_id;

        IF actual_count <> expected_count THEN
            RAISE EXCEPTION
                'Hub % expected % wards, found %',
                current_hub_id,
                expected_count,
                actual_count;
        END IF;
    END LOOP;
END $$;

COMMIT;
