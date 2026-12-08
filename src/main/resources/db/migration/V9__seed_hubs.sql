
BEGIN;

INSERT INTO hub (
    id,
    province_id,
    code,
    name,
    hub_type,
    address_line,
    phone,
    working_hours,
    is_active
)
VALUES
    (
        1, 92, 'HUB-CT-01',
        'Kargo Can Tho Pickup Hub',
        'PICKUP',
        'Dia chi demo - Khu vuc trung tam Can Tho',
        '0292000001',
        '07:00-20:00',
        TRUE
    ),
    (
        2, 92, 'HUB-CT-02',
        'Kargo Can Tho Transit Hub',
        'TRANSIT',
        'Dia chi demo - Khu vuc khai thac trung chuyen Can Tho',
        '0292000002',
        '00:00-23:59',
        TRUE
    ),
    (
        3, 79, 'HUB-HCM-01',
        'Kargo Ho Chi Minh Transit Hub',
        'TRANSIT',
        'Dia chi demo - Khu vuc trung tam TP Ho Chi Minh',
        '0280000001',
        '00:00-23:59',
        TRUE
    ),
    (
        4, 1, 'HUB-HN-01',
        'Kargo Ha Noi Transit Hub',
        'TRANSIT',
        'Dia chi demo - Khu vuc trung tam Ha Noi',
        '0240000001',
        '00:00-23:59',
        TRUE
    ),
    (
        5, 48, 'HUB-DN-01',
        'Kargo Da Nang Transit Hub',
        'TRANSIT',
        'Dia chi demo - Khu vuc trung tam Da Nang',
        '0236000001',
        '00:00-23:59',
        TRUE
    ),
    (
        6, 91, 'HUB-AG-01',
        'Kargo An Giang Delivery Hub',
        'DELIVERY',
        'Dia chi demo - Khu vuc trung tam An Giang',
        '0296000001',
        '07:00-20:00',
        TRUE
    ),
    (
        7, 68, 'HUB-DL-01',
        'Kargo Lam Dong Delivery Hub',
        'DELIVERY',
        'Dia chi demo - Khu vuc trung tam Lam Dong',
        '0263000001',
        '07:00-20:00',
        TRUE
    ),
    (
        8, 31, 'HUB-HP-01',
        'Kargo Hai Phong Delivery Hub',
        'DELIVERY',
        'Dia chi demo - Khu vuc trung tam Hai Phong',
        '0225000001',
        '07:00-20:00',
        TRUE
    );

-- Validate
DO $$
DECLARE
    total_hubs integer;
    invalid_provinces integer;
BEGIN
    SELECT COUNT(*) INTO total_hubs
    FROM hub;

    SELECT COUNT(*) INTO invalid_provinces
    FROM hub h
    LEFT JOIN province p ON p.id = h.province_id
    WHERE p.id IS NULL;

    IF total_hubs <> 8 THEN
        RAISE EXCEPTION
            'Expected 8 hubs, found %', total_hubs;
    END IF;

    IF invalid_provinces > 0 THEN
        RAISE EXCEPTION
            'Found % hubs with invalid province references',
            invalid_provinces;
    END IF;
END $$;

COMMIT;
