-- SND-2: đơn mẫu cho các Sender có sẵn (sender, sender2 từ V17; individual, expired từ V21).
-- unverified@kargo.vn chưa xác thực email nên không được có đơn.
-- Phí tính từ price_rate và surcharge theo đúng quy tắc của PricingService.
DO $$
DECLARE
    r           record;
    s           record;
    v_order     bigint;
    v_contract  bigint;
    v_table     bigint;
    v_divisor   int;
    v_from      bigint;
    v_to        bigint;
    v_actual    numeric;
    v_weight    numeric;
    v_base      numeric;
    v_extra     numeric;
    v_pickup    date;
    v_created   timestamptz;
    v_dsp       bigint := (SELECT u.id FROM user_account u JOIN role ro ON ro.id = u.role_id
                           WHERE ro.code = 'DISPATCHER' ORDER BY u.id LIMIT 1);
BEGIN
    FOR r IN
        SELECT * FROM (VALUES
            -- email, trạng thái, lấy sau (ngày), khung giờ, người nhận, SĐT, xã/phường, địa chỉ,
            -- loại hàng, mô tả, số kiện, kg, dài, rộng, cao, giá trị, dễ vỡ, dịch vụ, COD, lý do
            ('sender@kargo.vn',     'CONFIRMED', 1, 'MORNING',   'Trần Thị Bình',    '0912345601', 26740, '12 Lê Lợi',          'GENERAL',     'Đặc sản miền Tây',   2, 1.500, 30, 20, 15,   600000, false, 'STANDARD',  600000, NULL),
            ('sender@kargo.vn',     'PENDING',   2, 'AFTERNOON', 'Phạm Minh Đức',    '0912345602', 25747, '88 Yersin',          'FOOD',        'Trái cây sấy',       5, 2.000, 40, 30, 20,  1500000, false, 'EXPRESS',  1500000, NULL),
            ('sender@kargo.vn',     'DRAFT',     3, 'MORNING',   'Hoàng Thu Hà',     '0912345603', 31135, '5 Hai Bà Trưng',     'BULKY',       'Kệ gỗ tháo rời',     1, 18.000, 120, 60, 25, 2400000, false, 'STANDARD',       0, NULL),
            ('sender@kargo.vn',     'REJECTED',  1, 'EVENING',   'Đỗ Văn Long',      '0912345604', 26740, '300 Nguyễn Trãi',    'GENERAL',     NULL,                 1, 0.800, 20, 15, 10,   250000, false, 'EXPRESS',   250000, 'Địa chỉ giao không rõ ràng'),
            ('sender2@kargo.vn',    'CONFIRMED', 1, 'AFTERNOON', 'Nguyễn Hoài Nam',  '0912345605', 31135, '27 Trần Hưng Đạo',   'ELECTRONICS', 'Loa Bluetooth',      3, 1.200, 25, 25, 20,  2700000, true,  'EXPRESS',  2700000, NULL),
            ('sender2@kargo.vn',    'PENDING',   2, 'MORNING',   'Vũ Thị Lan',       '0912345606', 26740, '61 Pasteur',         'CLOTHING',    'Áo khoác',           4, 0.600, 35, 25, 8,   1200000, false, 'STANDARD', 1200000, NULL),
            ('sender2@kargo.vn',    'CANCELLED', 2, 'MORNING',   'Bùi Quang Huy',    '0912345607', 31135, '9 Mậu Thân',         'CLOTHING',    'Giày thể thao',      1, 1.000, 35, 22, 13,   890000, false, 'STANDARD',  890000, 'Khách đổi mẫu'),
            ('individual@kargo.vn', 'CONFIRMED', 1, 'MORNING',   'Lê Thị Mai',       '0912345608', 26740, '140 Đồng Khởi',      'DOCUMENT',    'Hồ sơ',              1, 0.300, 32, 23, 2,      NULL, false, 'EXPRESS',        0, NULL),
            ('individual@kargo.vn', 'PENDING',   2, 'EVENING',   'Ngô Gia Bảo',      '0912345609', 25747, '15 Cách Mạng Tháng 8', 'GENERAL',   'Đồ gốm thủ công',    1, 2.500, 30, 30, 30,   450000, true,  'STANDARD',  450000, NULL),
            ('individual@kargo.vn', 'DRAFT',     4, 'AFTERNOON', 'Trịnh Kim Anh',    '0912345610', 31135, '33 Ngô Quyền',       'CLOTHING',    NULL,                 2, 0.500, 30, 20, 5,    300000, false, 'STANDARD',  300000, NULL),
            ('expired@kargo.vn',    'PENDING',   2, 'MORNING',   'Đặng Hữu Phước',   '0912345611', 25747, '70 Phú Lợi',         'GENERAL',     'Phụ tùng xe máy',    2, 6.000, 40, 30, 30,  3200000, false, 'STANDARD', 3200000, NULL),
            ('expired@kargo.vn',    'DRAFT',     3, 'AFTERNOON', 'Lý Thanh Tâm',     '0912345612', 26740, '21 Võ Văn Tần',      'ELECTRONICS', 'Màn hình máy tính',  1, 5.500, 60, 45, 20,  4100000, true,  'EXPRESS',  4100000, NULL)
        ) AS t (email, status, days, slot, recipient, phone, ward, address, goods, descr, qty, kg, l, w, h,
                declared, fragile, service, cod, note)
    LOOP
        -- Sender không còn hoặc không hoạt động trên máy này thì bỏ qua
        SELECT u.id AS user_id, c.id AS customer_id, sa.id AS sender_id, sa.contract_id,
               COALESCE(a.contact_name, c.name) AS contact, COALESCE(a.contact_phone, c.phone) AS phone,
               COALESCE(a.address_line, '50 Nguyễn Văn Linh') AS address, COALESCE(a.ward_id, 31135) AS ward_id
        INTO s
        FROM user_account u
        JOIN customer c ON c.id = u.customer_id AND c.status = 'ACTIVE'
        JOIN sender_account sa ON sa.customer_id = c.id AND sa.is_active
        LEFT JOIN pickup_address a ON a.sender_account_id = sa.id AND a.is_default
        WHERE u.email = r.email;
        CONTINUE WHEN NOT FOUND;

        v_pickup := current_date + r.days;
        v_created := now() - interval '3 hours';

        -- hợp đồng đang chạy vào ngày lấy hàng thì dùng bảng giá hợp đồng, không thì bảng giá công khai
        SELECT k.id, k.price_table_id INTO v_contract, v_table FROM contract k
        WHERE k.id = s.contract_id AND k.status = 'ACTIVE' AND k.price_table_id IS NOT NULL
          AND k.start_date <= v_pickup AND (k.end_date IS NULL OR k.end_date >= v_pickup);
        IF v_table IS NULL THEN
            SELECT id INTO v_table FROM price_table
            WHERE is_public AND status = 'ACTIVE' AND effective_from <= v_pickup
              AND (effective_to IS NULL OR effective_to >= v_pickup)
            ORDER BY effective_from DESC, id DESC LIMIT 1;
        END IF;
        SELECT volumetric_divisor INTO v_divisor FROM price_table WHERE id = v_table;
        SELECT zone_id INTO v_from FROM ward_catalog WHERE id = s.ward_id;
        SELECT zone_id INTO v_to FROM ward_catalog WHERE id = r.ward;

        v_actual := r.kg * r.qty;
        v_weight := round(greatest(v_actual, round(r.l * r.w * r.h / v_divisor::numeric, 6) * r.qty), 3);
        SELECT base_price INTO v_base FROM price_rate
        WHERE price_table_id = v_table AND from_zone_id = v_from AND to_zone_id = v_to
          AND service_type = r.service::service_type AND v_weight >= weight_from_kg AND v_weight < weight_to_kg;
        CONTINUE WHEN v_base IS NULL; -- bảng giá trên máy này không có cước phù hợp
        v_base := round(v_base);

        v_order := nextval('app_id_seq');
        INSERT INTO shipment_order (id, customer_id, contract_id, price_table_id, pickup_ward_id, delivery_ward_id,
            from_zone_id, to_zone_id, created_by, waybill_no, service_type, status, reject_reason,
            pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
            recipient_name, recipient_phone, delivery_address_line, package_count,
            actual_weight_kg, chargeable_weight_kg, cod_amount, shipping_fee, fee_settlement, is_fragile,
            created_at, updated_at)
        VALUES (v_order, s.customer_id, v_contract, v_table, s.ward_id, r.ward,
            v_from, v_to, s.user_id, 'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0'),
            r.service::service_type, r.status::order_status, CASE WHEN r.status = 'REJECTED' THEN r.note END,
            s.contact, s.phone, s.address, v_pickup, r.slot,
            r.recipient, r.phone, r.address, r.qty,
            v_actual, v_weight, r.cod, v_base, 'SENDER_PAY', r.fragile, v_created, now());

        INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg,
                                length_cm, width_cm, height_cm, declared_value)
        VALUES (nextval('app_id_seq'), v_order, r.goods, r.descr, r.qty, r.kg, r.l, r.w, r.h, r.declared);

        INSERT INTO order_fee_line (id, order_id, line_type, description, amount)
        VALUES (nextval('app_id_seq'), v_order, 'BASE', 'Base rate', v_base);
        INSERT INTO order_fee_line (id, order_id, surcharge_id, line_type, description, amount)
        SELECT nextval('app_id_seq'), v_order, f.id, 'SURCHARGE', f.name,
               round(CASE WHEN f.calc_type = 'FIXED' THEN f.value
                          WHEN f.condition_type = 'COD' THEN r.cod * f.value / 100
                          ELSE v_base * f.value / 100 END)
        FROM (SELECT * FROM surcharge WHERE price_table_id = v_table AND is_active ORDER BY code) f
        WHERE COALESCE(NULLIF(f.condition_type, ''), 'ALL') IN ('ALL', 'ALWAYS', r.goods)
           OR (f.condition_type = 'COD' AND r.cod > 0)
           OR (f.condition_type = 'FRAGILE' AND r.fragile);

        SELECT COALESCE(sum(amount), 0) INTO v_extra FROM order_fee_line
        WHERE order_id = v_order AND line_type = 'SURCHARGE';
        UPDATE shipment_order SET surcharge_total = v_extra, total_fee = v_base + v_extra WHERE id = v_order;

        INSERT INTO order_status_history (id, order_id, actor_id, to_status, changed_at)
        VALUES (nextval('app_id_seq'), v_order, s.user_id,
                CASE WHEN r.status = 'DRAFT' THEN 'DRAFT' ELSE 'PENDING' END::order_status, v_created);
        IF r.status NOT IN ('DRAFT', 'PENDING') THEN
            INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at, note)
            VALUES (nextval('app_id_seq'), v_order, CASE WHEN r.status = 'CANCELLED' THEN s.user_id ELSE v_dsp END,
                    'PENDING', r.status::order_status, v_created + interval '1 hour', r.note);
        END IF;
    END LOOP;
END $$;
