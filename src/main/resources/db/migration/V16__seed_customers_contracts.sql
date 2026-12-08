BEGIN;

-- =====================================================
-- 1. CUSTOMERS
-- =====================================================
INSERT INTO customer (
    id,
    code,
    customer_type,
    name,
    tax_code,
    email,
    phone,
    address_line,
    status
)
VALUES
    (
        1,
        'CUST-001',
        'BUSINESS',
        'Công ty TNHH Thương mại Mekong',
        '1801234567',
        'ops@mekongtrade.vn',
        '02923888999',
        '120 Đường 30/4, Cần Thơ',
        'ACTIVE'
    ),
    (
        2,
        'CUST-002',
        'BUSINESS',
        'Công ty Cổ phần Bán lẻ Sài Gòn',
        '0309876543',
        'logistics@saigonretail.vn',
        '02838222111',
        '45 Nguyễn Huệ, TP. Hồ Chí Minh',
        'ACTIVE'
    );

-- =====================================================
-- 2. BANK ACCOUNTS
-- =====================================================
INSERT INTO bank_account (
    id,
    customer_id,
    bank_name,
    account_number,
    account_holder,
    is_default,
    is_active
)
VALUES
    (1, 1, 'Vietcombank', '0111000123456',  'CONG TY TNHH THUONG MAI MEKONG', TRUE, TRUE),
    (2, 2, 'Techcombank', '19035678901234', 'CONG TY CP BAN LE SAI GON',      TRUE, TRUE);

-- =====================================================
-- 3. CONTRACTS
-- =====================================================
INSERT INTO contract (
    id,
    customer_id,
    contract_no,
    start_date,
    end_date,
    status,
    signed_at,
    price_table_id,
    note
)
VALUES
    (
        1,
        1,
        'HD-2026-001',
        DATE '2026-01-01',
        DATE '2026-12-31',
        'ACTIVE',
        TIMESTAMPTZ '2026-01-01 09:00:00+07',
        1,
        'Hợp đồng vận chuyển tiêu chuẩn khu vực ĐBSCL & toàn quốc'
    ),
    (
        2,
        2,
        'HD-2026-002',
        DATE '2026-02-01',
        DATE '2027-01-31',
        'ACTIVE',
        TIMESTAMPTZ '2026-02-01 10:30:00+07',
        2,
        'Hợp đồng doanh nghiệp ưu đãi sản lượng lớn'
    );

-- =====================================================
-- 4. CONTRACT APPENDICES
-- =====================================================
INSERT INTO contract_appendix (
    id,
    contract_id,
    appendix_no,
    effective_from,
    effective_to,
    content,
    status
)
VALUES
    (
        1,
        1,
        'PL-01/HD-2026-001',
        DATE '2026-03-01',
        DATE '2026-12-31',
        'Bổ sung điều khoản đối soát COD định kỳ thứ 2 và thứ 5 hàng tuần.',
        'ACTIVE'
    ),
    (
        2,
        2,
        'PL-01/HD-2026-002',
        DATE '2026-04-01',
        DATE '2027-01-31',
        'Áp dụng chiết khấu sản lượng 5% cho đơn hàng nội vùng Đông Nam Bộ.',
        'ACTIVE'
    );

-- =====================================================
-- 5. VALIDATE SEED DATA
-- =====================================================
DO $$
BEGIN
    IF (SELECT COUNT(*) FROM customer) <> 2 THEN
        RAISE EXCEPTION 'Expected 2 customers';
    END IF;

    IF (SELECT COUNT(*) FROM contract) <> 2 THEN
        RAISE EXCEPTION 'Expected 2 contracts';
    END IF;

    IF (SELECT COUNT(*) FROM contract_appendix) <> 2 THEN
        RAISE EXCEPTION 'Expected 2 contract appendices';
    END IF;
END $$;

COMMIT;
