-- Dữ liệu thử cho luồng Sender trên máy dev (không phải migration).
-- Đăng nhập: shop@acme.test hoặc a@person.test, mật khẩu tạm Temp@12345.
INSERT INTO customer (id, code, customer_type, name, tax_code, email, phone, status) VALUES
  (10, 'C10', 'BUSINESS',   'Acme Co',      '0101234567', 'shop@acme.test', '0901234567', 'ACTIVE'),
  (11, 'C11', 'INDIVIDUAL', 'Nguyen Van A', NULL,         'a@person.test',  '0907654321', 'ACTIVE');
INSERT INTO contract (id, customer_id, contract_no, start_date, status) VALUES
  (10, 10, 'HD-10', current_date, 'ACTIVE'),
  (11, 11, 'HD-11', current_date, 'ACTIVE');
INSERT INTO user_account (id, role_id, customer_id, email, password_hash, must_change_password)
SELECT c.id, r.id, c.id, c.email, crypt('Temp@12345', gen_salt('bf', 10)), true
FROM customer c, role r WHERE c.id IN (10, 11) AND r.code = 'SENDER';
INSERT INTO sender_account (id, customer_id, contract_id, code, display_name, phone)
SELECT c.id, c.id, c.id, 'SND' || c.id, c.name, c.phone FROM customer c WHERE c.id IN (10, 11);
