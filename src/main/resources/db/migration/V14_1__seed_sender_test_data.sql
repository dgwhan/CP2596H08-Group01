-- Seed: 2 tài khoản Sender thử (khách hàng, hợp đồng, ngân hàng, địa chỉ lấy hàng) và 10 đơn mẫu đủ trạng thái.
-- Đăng nhập: shop@acme.test (doanh nghiệp, có hợp đồng) hoặc a@person.test (cá nhân, giá công khai), mật khẩu Kargo@123.

INSERT INTO customer (id, code, customer_type, name, tax_code, email, phone, address_line,
                      representative_name, contact_name, status) VALUES
  (10, 'C10', 'BUSINESS',   'Acme Co',      '0101234567', 'shop@acme.test', '0901234567', '120 Đường 30/4, Cần Thơ', 'Trần Minh Khoa', 'Trần Minh Khoa', 'ACTIVE'),
  (11, 'C11', 'INDIVIDUAL', 'Nguyễn Văn A', NULL,         'a@person.test',  '0907654321', NULL,                       NULL,             NULL,             'ACTIVE');

INSERT INTO user_account (id, role_id, customer_id, email, password_hash, phone)
SELECT c.id, r.id, c.id, c.email, crypt('Kargo@123', gen_salt('bf', 10)), c.phone
FROM customer c, role r WHERE c.id IN (10, 11) AND r.code = 'SENDER';

INSERT INTO contract (id, customer_id, contract_no, start_date, end_date, status, signed_at,
                      price_table_id, created_by, contact_email)
SELECT 10, 10, 'HD-10', current_date - 30, current_date + 335, 'ACTIVE', now() - interval '30 days',
       p.id, u.id, 'shop@acme.test'
FROM price_table p, user_account u WHERE p.code = 'PT-2026-VIP' AND u.email = 'admin@kargo.vn';

INSERT INTO bank_account (id, customer_id, bank_name, account_number, account_holder, is_default) VALUES
  (10, 10, 'Vietcombank', '0000000010', 'ACME CO',      true),
  (11, 11, 'Techcombank', '0000000011', 'NGUYEN VAN A', true);
UPDATE customer SET contract_id = 10, bank_account_id = 10 WHERE id = 10;
UPDATE customer SET bank_account_id = 11 WHERE id = 11;

INSERT INTO pickup_address (id, customer_id, ward_id, contact_name, contact_phone, address_line, is_default) VALUES
  (10, 10, 31135, 'Trần Minh Khoa', '0901234567', '120 Đường 30/4',      true),
  (11, 10, 25747, 'Lê Thu Thảo',    '0901234568', '45 Đại lộ Bình Dương', false),
  (12, 11, 31135, 'Nguyễn Văn A',   '0907654321', '15 Hòa Bình',         true);

-- Đơn hàng: path là các trạng thái đã đi qua, phần tử cuối là trạng thái hiện tại.
-- Đơn DELIVERED để COD = 0 vì file này không tạo dữ liệu thu hộ và đối soát.
CREATE TEMP TABLE sample_order ON COMMIT DROP AS
SELECT nextval('app_id_seq') AS id, t.*, path[cardinality(path)] AS status,
       least(now(), current_date + days + time '09:00') - interval '1 day' AS created_at
FROM (VALUES
  (10, '{DRAFT}'::order_status[],              3, 'MORNING',   'Hoàng Thu Hà',    '0912345701', 26740, '12 Lê Lợi',        'BULKY',       'Kệ gỗ tháo rời', 1, 18.0, 120, 60, 25, 2400000, false, 'STANDARD'::service_type,      0, NULL),
  (10, '{PENDING}',                            2, 'AFTERNOON', 'Phạm Minh Đức',   '0912345702', 25747, '88 Yersin',        'FOOD',        'Trái cây sấy',   5,  2.0,  40, 30, 20, 1500000, false, 'EXPRESS',               1500000, NULL),
  (10, '{PENDING,CONFIRMED}',                  1, 'MORNING',   'Trần Thị Bình',   '0912345703', 26740, '61 Pasteur',       'CLOTHING',    'Áo khoác',       4,  0.6,  35, 25,  8, 1200000, false, 'STANDARD',              1200000, NULL),
  (10, '{PENDING,CONFIRMED,PICKED_UP,IN_TRANSIT}', -2, 'MORNING', 'Nguyễn Hoài Nam', '0912345704', 26740, '27 Trần Hưng Đạo', 'ELECTRONICS', 'Loa Bluetooth', 3, 1.2, 25, 25, 20, 2700000, true, 'EXPRESS',              2700000, NULL),
  (10, '{PENDING,CONFIRMED,PICKED_UP,IN_TRANSIT,OUT_FOR_DELIVERY,DELIVERED}', -5, 'AFTERNOON', 'Vũ Thị Lan', '0912345705', 25747, '70 Phú Lợi', 'GENERAL', 'Phụ tùng xe máy', 2, 6.0, 40, 30, 30, 3200000, false, 'STANDARD', 0, NULL),
  (10, '{PENDING,REJECTED}',                   1, 'EVENING',   'Đỗ Văn Long',     '0912345706', 26740, '300 Nguyễn Trãi',  'GENERAL',     NULL,             1,  0.8,  20, 15, 10,  250000, false, 'EXPRESS',                250000, 'Địa chỉ giao không rõ ràng'),
  (11, '{DRAFT}',                              4, 'AFTERNOON', 'Trịnh Kim Anh',   '0912345707', 31135, '33 Ngô Quyền',     'CLOTHING',    NULL,             2,  0.5,  30, 20,  5,  300000, false, 'STANDARD',               300000, NULL),
  (11, '{PENDING}',                            2, 'EVENING',   'Ngô Gia Bảo',     '0912345708', 25747, '15 Yersin',        'GENERAL',     'Đồ gốm thủ công', 1, 2.5,  30, 30, 30,  450000, true,  'STANDARD',               450000, NULL),
  (11, '{PENDING,CONFIRMED,PICKED_UP,IN_TRANSIT,OUT_FOR_DELIVERY,DELIVERED}', -4, 'MORNING', 'Lê Thị Mai', '0912345709', 26740, '140 Đồng Khởi', 'DOCUMENT', 'Hồ sơ', 1, 0.3, 32, 23, 2, NULL, false, 'EXPRESS', 0, NULL),
  (11, '{PENDING,CANCELLED}',                  2, 'MORNING',   'Bùi Quang Huy',   '0912345710', 31135, '9 Mậu Thân',       'CLOTHING',    'Giày thể thao',  1,  1.0,  35, 22, 13,  890000, false, 'STANDARD',               890000, 'Khách đổi mẫu')
) AS t (customer_id, path, days, slot, recipient, phone, ward_id, address, goods, descr, qty, kg, l, w, h,
        declared, fragile, service, cod, note);

-- Phí lấy từ price_rate và surcharge theo quy tắc của PricingService
INSERT INTO shipment_order (id, customer_id, contract_id, price_table_id, pickup_ward_id, delivery_ward_id,
    from_zone_id, to_zone_id, created_by, waybill_no, service_type, status, reject_reason,
    pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
    recipient_name, recipient_phone, delivery_address_line, package_count, actual_weight_kg, chargeable_weight_kg,
    is_fragile, cod_amount, shipping_fee, fee_settlement, created_at, updated_at)
SELECT s.id, c.id, c.contract_id, p.id, a.ward_id, s.ward_id,
    wf.zone_id, wt.zone_id, c.id, 'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0'), s.service, s.status,
    CASE WHEN s.status = 'REJECTED' THEN s.note END,
    a.contact_name, a.contact_phone, a.address_line, current_date + s.days, s.slot,
    s.recipient, s.phone, s.address, s.qty, s.kg * s.qty, x.weight,
    s.fragile, s.cod, r.base_price, 'SENDER_PAY',
    s.created_at, s.created_at + (cardinality(s.path) - 1) * interval '12 hours'
FROM sample_order s
JOIN customer c ON c.id = s.customer_id
JOIN pickup_address a ON a.customer_id = c.id AND a.is_default
LEFT JOIN contract k ON k.id = c.contract_id
JOIN price_table p ON p.id = k.price_table_id OR (k.id IS NULL AND p.code = 'PT-2026-STD')
JOIN ward_catalog wf ON wf.id = a.ward_id
JOIN ward_catalog wt ON wt.id = s.ward_id
CROSS JOIN LATERAL (SELECT round(greatest(s.kg, round(s.l * s.w * s.h / p.volumetric_divisor::numeric, 6)) * s.qty, 3) AS weight) x
JOIN price_rate r ON r.price_table_id = p.id AND r.from_zone_id = wf.zone_id AND r.to_zone_id = wt.zone_id
    AND r.service_type = s.service AND x.weight >= r.weight_from_kg AND x.weight < r.weight_to_kg;

INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg, length_cm, width_cm, height_cm, declared_value)
SELECT nextval('app_id_seq'), id, goods, descr, qty, kg, l, w, h, declared FROM sample_order;

INSERT INTO order_fee_line (id, order_id, line_type, description, amount)
SELECT nextval('app_id_seq'), o.id, 'BASE', 'Base rate', o.shipping_fee
FROM shipment_order o JOIN sample_order s USING (id);

INSERT INTO order_fee_line (id, order_id, surcharge_id, line_type, description, amount)
SELECT nextval('app_id_seq'), o.id, f.id, 'SURCHARGE', f.name,
       round(CASE WHEN f.calc_type = 'FIXED' THEN f.value
                  WHEN f.condition_type = 'COD' THEN s.cod * f.value / 100
                  ELSE o.shipping_fee * f.value / 100 END)
FROM shipment_order o JOIN sample_order s USING (id)
JOIN surcharge f ON f.price_table_id = o.price_table_id AND f.is_active
WHERE f.condition_type IN ('ALL', s.goods) OR (f.condition_type = 'COD' AND s.cod > 0);

UPDATE shipment_order o SET surcharge_total = f.total - o.shipping_fee, total_fee = f.total
FROM (SELECT order_id, sum(amount) AS total FROM order_fee_line GROUP BY order_id) f
WHERE f.order_id = o.id AND o.id IN (SELECT id FROM sample_order);

INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at, note)
SELECT nextval('app_id_seq'), s.id,
       CASE WHEN h.st IN ('DRAFT', 'PENDING', 'CANCELLED') THEN s.customer_id ELSE d.id END,
       s.path[h.n - 1], h.st, s.created_at + (h.n - 1) * interval '12 hours',
       CASE WHEN h.n > 1 AND h.n = cardinality(s.path) THEN s.note END
FROM sample_order s
CROSS JOIN LATERAL unnest(s.path) WITH ORDINALITY AS h (st, n)
CROSS JOIN (SELECT id FROM user_account WHERE email = 'dispatcher@kargo.vn') d;

DO $$
BEGIN
    IF (SELECT count(*) FROM shipment_order WHERE customer_id IN (10, 11) AND total_fee > 0) <> 10 THEN
        RAISE EXCEPTION 'Expected 10 priced sample orders';
    END IF;
END $$;
