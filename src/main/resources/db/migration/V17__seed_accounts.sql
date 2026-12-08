BEGIN;

-- =====================================================
-- 1. USER ACCOUNTS FOR REMAINING ROLES
--    Default password for demo accounts: Kargo@123
-- =====================================================
INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status)
SELECT 2, id, 1, 'sender@kargo.vn', crypt('Kargo@123', gen_salt('bf', 10)), '0901000001', 'ACTIVE'
FROM role WHERE code = 'SENDER';

INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status)
SELECT 3, id, NULL, 'dispatcher@kargo.vn', crypt('Kargo@123', gen_salt('bf', 10)), '0901000002', 'ACTIVE'
FROM role WHERE code = 'DISPATCHER';

INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status)
SELECT 4, id, NULL, 'driver@kargo.vn', crypt('Kargo@123', gen_salt('bf', 10)), '0901000003', 'ACTIVE'
FROM role WHERE code = 'DRIVER';

INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status)
SELECT 5, id, NULL, 'delivery@kargo.vn', crypt('Kargo@123', gen_salt('bf', 10)), '0901000004', 'ACTIVE'
FROM role WHERE code = 'DELIVERYPERSON';

INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status)
SELECT 6, id, NULL, 'accountant@kargo.vn', crypt('Kargo@123', gen_salt('bf', 10)), '0901000005', 'ACTIVE'
FROM role WHERE code = 'ACCOUNTANT';

INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status)
SELECT 7, id, 2, 'sender2@kargo.vn', crypt('Kargo@123', gen_salt('bf', 10)), '0901000006', 'ACTIVE'
FROM role WHERE code = 'SENDER';

-- =====================================================
-- 2. INTERNAL STAFF PROFILES
-- =====================================================
INSERT INTO staff_profile (id, user_id, hub_id)
VALUES
    (1, 1, 2), -- ADMIN -> HUB-CT-02
    (2, 3, 2), -- DISPATCHER -> HUB-CT-02
    (3, 4, 2), -- DRIVER -> HUB-CT-02
    (4, 5, 1), -- DELIVERYPERSON -> HUB-CT-01
    (5, 6, 3); -- ACCOUNTANT -> HUB-HCM-01

-- =====================================================
-- 3. SENDER ACCOUNTS & PICKUP ADDRESSES
-- =====================================================
INSERT INTO sender_account (
    id,
    customer_id,
    contract_id,
    bank_account_id,
    code,
    display_name,
    phone,
    is_active
)
VALUES
    (1, 1, 1, 1, 'SND-001', 'Mekong Trade - Kho Cần Thơ',      '02923888999', TRUE),
    (2, 2, 2, 2, 'SND-002', 'Sài Gòn Retail - Kho Trung Tâm', '02838222111', TRUE);

INSERT INTO pickup_address (
    id,
    sender_account_id,
    ward_id,
    contact_name,
    contact_phone,
    address_line,
    is_default,
    is_active
)
VALUES
    (1, 1, 31135, 'Nguyễn Văn An',  '0901000001', '120 Đường 30/4, Phường Ninh Kiều',         TRUE, TRUE),
    (2, 2, 25747, 'Trần Thị Bình', '0901000006', '45 Đại lộ Bình Dương, Phường Thủ Dầu Một', TRUE, TRUE);

-- =====================================================
-- 4. VALIDATE SEED DATA
-- =====================================================
DO $$
DECLARE
    missing_roles integer;
BEGIN
    SELECT COUNT(*) INTO missing_roles
    FROM role r
    LEFT JOIN user_account ua ON ua.role_id = r.id
    WHERE ua.id IS NULL;

    IF missing_roles > 0 THEN
        RAISE EXCEPTION 'Found % role(s) without any user_account', missing_roles;
    END IF;

    IF (SELECT COUNT(*) FROM staff_profile) <> 5 THEN
        RAISE EXCEPTION 'Expected 5 staff profiles';
    END IF;

    IF (SELECT COUNT(*) FROM sender_account) <> 2 THEN
        RAISE EXCEPTION 'Expected 2 sender accounts';
    END IF;

    IF (SELECT COUNT(*) FROM pickup_address) <> 2 THEN
        RAISE EXCEPTION 'Expected 2 pickup addresses';
    END IF;
END $$;

COMMIT;
