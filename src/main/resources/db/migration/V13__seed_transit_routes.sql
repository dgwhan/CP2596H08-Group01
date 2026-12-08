
BEGIN;

-- =====================================================
-- 1. PRE-SEED VALIDATION
-- =====================================================

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM transit_route) THEN
        RAISE EXCEPTION
            'transit_route is not empty. Abort seed to avoid duplicates.';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM network_version
        WHERE id = 1
          AND version_no = 1
          AND status = 'PUBLISHED'
    ) THEN
        RAISE EXCEPTION
            'Published network version V1 was not found.';
    END IF;

    IF (SELECT COUNT(*) FROM hub WHERE id BETWEEN 1 AND 8) <> 8 THEN
        RAISE EXCEPTION
            'Expected 8 demo hubs with IDs 1-8.';
    END IF;
END $$;

-- =====================================================
-- 2. DEFINE LOGICAL ROUTE CONNECTIONS
-- =====================================================

WITH route_pairs (
    from_hub_id,
    to_hub_id,
    distance_km,
    est_minutes,
    transport_mode
) AS (
    VALUES
        -- Can Tho Pickup <-> Can Tho Transit
        (1::bigint, 2::bigint, 15.00::numeric, 30, 'ROAD'::transport_mode),

        -- Can Tho Transit <-> Ho Chi Minh
        (2::bigint, 3::bigint, 170.00::numeric, 240, 'ROAD'::transport_mode),
        (2::bigint, 3::bigint, 190.00::numeric, 600, 'WATER'::transport_mode),

        -- Can Tho Transit <-> An Giang
        (2::bigint, 6::bigint, 110.00::numeric, 150, 'ROAD'::transport_mode),
        (2::bigint, 6::bigint, 130.00::numeric, 420, 'WATER'::transport_mode),

        -- Ho Chi Minh <-> Lam Dong
        (3::bigint, 7::bigint, 300.00::numeric, 420, 'ROAD'::transport_mode),

        -- Ho Chi Minh <-> Da Nang
        (3::bigint, 5::bigint, 850.00::numeric, 900, 'ROAD'::transport_mode),

        -- Da Nang <-> Ha Noi
        (5::bigint, 4::bigint, 760.00::numeric, 840, 'ROAD'::transport_mode),
        (5::bigint, 4::bigint, 790.00::numeric, 900, 'RAIL'::transport_mode),

        -- Ha Noi <-> Hai Phong
        (4::bigint, 8::bigint, 120.00::numeric, 120, 'ROAD'::transport_mode),
        (4::bigint, 8::bigint, 102.00::numeric, 120, 'RAIL'::transport_mode)
),
directed_routes AS (
    -- Forward direction
    SELECT
        from_hub_id,
        to_hub_id,
        distance_km,
        est_minutes,
        transport_mode
    FROM route_pairs

    UNION ALL

    -- Reverse direction
    SELECT
        to_hub_id,
        from_hub_id,
        distance_km,
        est_minutes,
        transport_mode
    FROM route_pairs
),
numbered_routes AS (
    SELECT
        ROW_NUMBER() OVER (
            ORDER BY
                from_hub_id,
                to_hub_id,
                transport_mode
        ) AS id,
        from_hub_id,
        to_hub_id,
        distance_km,
        est_minutes,
        transport_mode
    FROM directed_routes
)
INSERT INTO transit_route (
    id,
    network_version_id,
    from_hub_id,
    to_hub_id,
    distance_km,
    est_minutes,
    transport_mode,
    is_active
)
SELECT
    id,
    1,
    from_hub_id,
    to_hub_id,
    distance_km,
    est_minutes,
    transport_mode,
    TRUE
FROM numbered_routes;

-- =====================================================
-- 3. VALIDATE SEEDED ROUTES
-- =====================================================

DO $$
DECLARE
    total_routes integer;
    inactive_routes integer;
    invalid_routes integer;
BEGIN
    SELECT COUNT(*)
    INTO total_routes
    FROM transit_route
    WHERE network_version_id = 1;

    SELECT COUNT(*)
    INTO inactive_routes
    FROM transit_route
    WHERE network_version_id = 1
      AND is_active = FALSE;

    SELECT COUNT(*)
    INTO invalid_routes
    FROM transit_route tr
    LEFT JOIN hub h1 ON h1.id = tr.from_hub_id
    LEFT JOIN hub h2 ON h2.id = tr.to_hub_id
    WHERE tr.network_version_id = 1
      AND (
          h1.id IS NULL
          OR h2.id IS NULL
          OR tr.from_hub_id = tr.to_hub_id
          OR tr.distance_km <= 0
          OR tr.est_minutes <= 0
      );

    IF total_routes <> 22 THEN
        RAISE EXCEPTION
            'Expected 22 routes, found %', total_routes;
    END IF;

    IF inactive_routes <> 0 THEN
        RAISE EXCEPTION
            'Found % inactive demo routes', inactive_routes;
    END IF;

    IF invalid_routes <> 0 THEN
        RAISE EXCEPTION
            'Found % invalid demo routes', invalid_routes;
    END IF;
END $$;

COMMIT;
