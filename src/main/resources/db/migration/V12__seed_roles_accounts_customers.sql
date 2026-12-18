-- =====================================================================
-- V12__seed_roles_accounts_customers.sql
-- Seed: Roles, staff & sender accounts, staff profiles, customers,
--       contracts, bank accounts, pickup addresses & system settings
-- =====================================================================

BEGIN;

-- 1. Roles
INSERT INTO role (code, name) VALUES
    ('ADMIN',          'Admin'),
    ('SENDER',         'Sender'),
    ('DISPATCHER',     'Dispatcher'),
    ('DRIVER',         'Driver'),
    ('DELIVERYPERSON', 'Delivery person'),
    ('ACCOUNTANT',     'Accountant');

-- 2. Internal user accounts (Admin@123 for admin, Kargo@123 for others)
INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status)
SELECT 1, id, NULL, 'admin@kargo.vn', crypt('Admin@123', gen_salt('bf', 10)), '0901000000', 'ACTIVE'
FROM role WHERE code = 'ADMIN';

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

-- 3. Staff profiles (standardized: DRIVER, DELIVERY, DISPATCHER, ACCOUNTANT)
INSERT INTO staff_profile (id, user_id, hub_id, employee_code, full_name, phone, staff_type, status)
VALUES
    (1, 3, 2, 'DSP-001', 'Nguyễn Thị Lan Anh',   '0901000002', 'DISPATCHER', 'ACTIVE'),
    (2, 4, 2, 'DRV-001', 'Trần Văn Tài',         '0901000003', 'DRIVER',     'ACTIVE'),
    (3, 5, 1, 'DLV-001', 'Lê Hoàng Giao',        '0901000004', 'DELIVERY',   'ACTIVE'),
    (4, 6, 3, 'ACC-001', 'Nguyễn Dương Ngọc Hân','0901000005', 'ACCOUNTANT', 'ACTIVE');

-- 4. Customers (business + test records)
INSERT INTO customer (id, code, customer_type, name, tax_code, email, phone, address_line, representative_name, status)
VALUES
    (1,  'CUST-001',    'BUSINESS',   'Công ty TNHH Thương mại Mekong', '1801234567', 'ops@mekongtrade.vn',        '02923888999', '120 Đường 30/4, Cần Thơ',       'Nguyễn Văn An',  'ACTIVE'),
    (2,  'CUST-002',    'BUSINESS',   'Công ty Cổ phần Bán lẻ Sài Gòn', '0309876543', 'logistics@saigonretail.vn', '02838222111', '45 Nguyễn Huệ, TP. Hồ Chí Minh','Trần Thị Bình',  'ACTIVE'),
    (21, 'CUS-TEST-21', 'INDIVIDUAL', 'Lê Minh Châu',                    NULL,        'individual@kargo.vn',       '0901000021',  NULL,                            NULL,             'ACTIVE'),
    (22, 'CUS-TEST-22', 'INDIVIDUAL', 'Phạm Quốc Duy',                   NULL,        'unverified@kargo.vn',       '0901000022',  NULL,                            NULL,             'PENDING'),
    (23, 'CUS-TEST-23', 'BUSINESS',   'Công ty TNHH Hết Hạn',            '0319999023', 'expired@kargo.vn',          '0901000023',  NULL,                            'Võ Thị Hạnh',    'ACTIVE');

-- 5. Bank accounts
INSERT INTO bank_account (id, customer_id, bank_name, account_number, account_holder, is_default, is_active)
VALUES
    (1, 1, 'Vietcombank', '0111000123456',  'CONG TY TNHH THUONG MAI MEKONG', TRUE, TRUE),
    (2, 2, 'Techcombank', '19035678901234', 'CONG TY CP BAN LE SAI GON',      TRUE, TRUE);

-- 6. Contracts & Appendices
INSERT INTO contract (id, customer_id, contract_no, start_date, end_date, status, signed_at, price_table_id, created_by, contact_email, note)
VALUES
    (1,  1,  'HD-2026-001', DATE '2026-01-01', DATE '2026-12-31', 'ACTIVE',  TIMESTAMPTZ '2026-01-01 09:00:00+07', 1, 1, 'ops@mekongtrade.vn',        'Hợp đồng vận chuyển tiêu chuẩn khu vực ĐBSCL & toàn quốc'),
    (2,  2,  'HD-2026-002', DATE '2026-02-01', DATE '2027-01-31', 'ACTIVE',  TIMESTAMPTZ '2026-02-01 10:30:00+07', 2, 1, 'logistics@saigonretail.vn', 'Hợp đồng doanh nghiệp ưu đãi sản lượng lớn'),
    (21, 23, 'HD-TEST-21',  DATE '2025-01-01', DATE '2025-12-31', 'EXPIRED', TIMESTAMPTZ '2025-01-01 09:00:00+07', 2, 1, 'expired@kargo.vn',          'Hợp đồng thử nghiệm đã hết hạn');

INSERT INTO contract_appendix (id, contract_id, appendix_no, effective_from, effective_to, content, status)
VALUES
    (1, 1, 'PL-01/HD-2026-001', DATE '2026-03-01', DATE '2026-12-31', 'Bổ sung điều khoản đối soát COD định kỳ thứ 2 và thứ 5 hàng tuần.', 'ACTIVE'),
    (2, 2, 'PL-01/HD-2026-002', DATE '2026-04-01', DATE '2027-01-31', 'Áp dụng chiết khấu sản lượng 5% cho đơn hàng nội vùng Đông Nam Bộ.', 'ACTIVE');

UPDATE customer SET contract_id = 1,  bank_account_id = 1    WHERE id = 1;
UPDATE customer SET contract_id = 2,  bank_account_id = 2    WHERE id = 2;
UPDATE customer SET contract_id = 21, bank_account_id = NULL WHERE id = 23;

-- 7. Sender user accounts & pickup addresses
INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status, email_verified_at)
SELECT v.id, r.id, v.customer_id, v.email, crypt('Kargo@123', gen_salt('bf', 10)), v.phone, 'ACTIVE', v.verified
FROM (VALUES
        (2,  1,  'sender@kargo.vn',     '0901000001', now()),
        (7,  2,  'sender2@kargo.vn',    '0901000006', now()),
        (21, 21, 'individual@kargo.vn', '0901000021', now()),
        (22, 22, 'unverified@kargo.vn', '0901000022', NULL::timestamptz),
        (23, 23, 'expired@kargo.vn',    '0901000023', now())
     ) AS v(id, customer_id, email, phone, verified),
     role r
WHERE r.code = 'SENDER';

INSERT INTO pickup_address (id, customer_id, ward_id, contact_name, contact_phone, address_line, is_default, is_active)
VALUES
    (1,  1,  31135, 'Nguyễn Văn An',  '0901000001', '120 Đường 30/4, Phường Ninh Kiều',         TRUE, TRUE),
    (2,  2,  25747, 'Trần Thị Bình', '0901000006', '45 Đại lộ Bình Dương, Phường Thủ Dầu Một', TRUE, TRUE),
    (21, 21, 31135, 'Lê Minh Châu',  '0901000021', '15 Hòa Bình, Phường Ninh Kiều',            TRUE, TRUE);

-- 8. System settings
INSERT INTO system_setting (id, key, value, description)
VALUES
    (1, 'DOC_WARNING_DAYS',         '30', 'Days before document expiry to warn'),
    (2, 'payroll.cod_deduct_max_pct', '50', 'Maximum percentage of payroll that can be deducted for COD debt per period');

COMMIT;

