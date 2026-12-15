-- SND-1: tài khoản ngân hàng mới chỉ áp dụng từ kỳ đối soát kế tiếp.
-- ACC-4 chọn tài khoản có effective_from <= ngày bắt đầu kỳ, nên kỳ đang chạy hoặc đã chốt vẫn dùng tài khoản cũ.
ALTER TABLE bank_account ADD COLUMN effective_from date NOT NULL DEFAULT current_date;
UPDATE bank_account SET effective_from = created_at::date;

-- =====================================================
-- Sender thử nghiệm cho luồng tự đăng ký (mật khẩu: Kargo@123)
--   individual@kargo.vn : cá nhân, đã xác thực, không hợp đồng -> thử nâng cấp BUSINESS, khai báo ngân hàng
--   unverified@kargo.vn : cá nhân, chưa xác thực email -> không đăng nhập được, thử gửi lại link
--   expired@kargo.vn    : doanh nghiệp, hợp đồng đã hết hạn -> dùng bảng giá công khai
-- =====================================================
INSERT INTO customer (id, code, customer_type, name, tax_code, email, phone, representative_name, status)
VALUES
    (21, 'CUS-TEST-21', 'INDIVIDUAL', 'Lê Minh Châu',          NULL,         'individual@kargo.vn', '0901000021', NULL,          'ACTIVE'),
    (22, 'CUS-TEST-22', 'INDIVIDUAL', 'Phạm Quốc Duy',         NULL,         'unverified@kargo.vn', '0901000022', NULL,          'PENDING'),
    (23, 'CUS-TEST-23', 'BUSINESS',   'Công ty TNHH Hết Hạn',  '0319999023', 'expired@kargo.vn',    '0901000023', 'Võ Thị Hạnh', 'ACTIVE');

INSERT INTO contract (id, customer_id, contract_no, start_date, end_date, status, signed_at, price_table_id, note)
VALUES (21, 23, 'HD-TEST-21', DATE '2025-01-01', DATE '2025-12-31', 'EXPIRED', TIMESTAMPTZ '2025-01-01 09:00+07', 2,
        'Hợp đồng thử nghiệm đã hết hạn');

INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone, status, email_verified_at)
SELECT v.id, r.id, v.customer_id, v.email, crypt('Kargo@123', gen_salt('bf', 10)), v.phone, 'ACTIVE', v.verified
FROM (VALUES
        (21, 21, 'individual@kargo.vn', '0901000021', now()),
        (22, 22, 'unverified@kargo.vn', '0901000022', NULL::timestamptz),
        (23, 23, 'expired@kargo.vn',    '0901000023', now())
     ) AS v(id, customer_id, email, phone, verified),
     role r
WHERE r.code = 'SENDER';

INSERT INTO sender_account (id, customer_id, contract_id, code, display_name, phone, is_active)
VALUES
    (21, 21, NULL, 'SND21', 'Lê Minh Châu',         '0901000021', TRUE),
    (22, 22, NULL, 'SND22', 'Phạm Quốc Duy',        '0901000022', TRUE),
    (23, 23, 21,   'SND23', 'Công ty TNHH Hết Hạn', '0901000023', TRUE);

INSERT INTO pickup_address (id, sender_account_id, ward_id, contact_name, contact_phone, address_line, is_default, is_active)
VALUES (21, 21, 31135, 'Lê Minh Châu', '0901000021', '15 Hòa Bình, Phường Ninh Kiều', TRUE, TRUE);
