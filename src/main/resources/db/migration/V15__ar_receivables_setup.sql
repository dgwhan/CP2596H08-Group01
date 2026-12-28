-- ACC-3 (Accounts Receivable): constraints, audit timestamp, and demo DELIVERED/RETURNED non-COD orders.

-- 1. Guarantee each shipment order can appear in at most one invoice line
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_invoice_line_order'
    ) THEN
        ALTER TABLE invoice_line
            ADD CONSTRAINT uq_invoice_line_order UNIQUE (order_id);
    END IF;
END $$;

-- 2. Track creation timestamp on adjustment notes for period statement filtering
ALTER TABLE adjustment_note
    ADD COLUMN IF NOT EXISTS created_at timestamptz NOT NULL DEFAULT now();

-- 3. Seed completed non-COD contract orders (DELIVERED / RETURNED) for AR billing demos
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
    v_discount  numeric;
    v_disc_pct  numeric;
    v_pickup    date;
    v_created   timestamptz;
    v_dsp       bigint := (SELECT u.id FROM user_account u JOIN role ro ON ro.id = u.role_id
                           WHERE ro.code = 'DISPATCHER' ORDER BY u.id LIMIT 1);
BEGIN
    FOR r IN
        SELECT * FROM (VALUES
            ('sender@kargo.vn',  'DELIVERED', 18, 'MORNING',   'Công ty Minh Phát',     '0912345701', 26740, '18 Nguyễn Huệ',       'GENERAL',     'Linh kiện đóng gói',   2, 3.000, 35, 25, 20,  800000, false, 'STANDARD'),
            ('sender@kargo.vn',  'DELIVERED', 12, 'AFTERNOON', 'Kho vận Tây Đô',       '0912345702', 25747, '42 Đại lộ Bình Dương', 'BULKY',       'Thùng hàng tiêu dùng',  3, 6.000, 50, 40, 30, 1500000, false, 'STANDARD'),
            ('sender@kargo.vn',  'RETURNED',   7, 'MORNING',   'Nhà sách Phương Nam',  '0912345703', 31135, '99 Hai Bà Trưng',     'DOCUMENT',    'Hợp đồng và chứng từ',  1, 0.500, 30, 22,  3,    NULL, false, 'EXPRESS'),
            ('sender@kargo.vn',  'DELIVERED',  3, 'AFTERNOON', 'Siêu thị Co.op Cần Thơ','0912345704', 26740, '1 Hòa Bình',          'FOOD',        'Thực phẩm khô đóng hộp',4, 4.500, 45, 35, 25, 2200000, true,  'EXPRESS'),
            ('sender2@kargo.vn', 'DELIVERED', 15, 'MORNING',   'Cửa hàng Gia Dụng An', '0912345705', 31135, '120 Trần Hưng Đạo',   'ELECTRONICS', 'Thiết bị văn phòng',    2, 2.500, 40, 30, 25, 3100000, true,  'EXPRESS'),
            ('sender2@kargo.vn', 'DELIVERED',  5, 'EVENING',   'Showroom Ánh Dương',   '0912345706', 26740, '210 Cách Mạng Tháng 8','CLOTHING',   'Đồng phục nhân viên',   3, 2.000, 40, 30, 15, 1800000, false, 'STANDARD')
        ) AS t (email, status, days_ago, slot, recipient, phone, ward, address, goods, descr, qty, kg, l, w, h,
                declared, fragile, service)
    LOOP
        SELECT u.id AS user_id, c.id AS customer_id, c.contract_id,
               COALESCE(a.contact_name, c.name) AS contact, COALESCE(a.contact_phone, c.phone) AS phone,
               COALESCE(a.address_line, '50 Nguyễn Văn Linh') AS address, COALESCE(a.ward_id, 31135) AS ward_id
        INTO s
        FROM user_account u
        JOIN customer c ON c.id = u.customer_id AND c.status = 'ACTIVE'
        LEFT JOIN pickup_address a ON a.customer_id = c.id AND a.is_default
        WHERE u.email = r.email;
        CONTINUE WHEN NOT FOUND;

        v_pickup  := current_date - r.days_ago;
        v_created := (v_pickup::timestamptz + interval '8 hours');

        SELECT k.id, k.price_table_id, COALESCE(k.discount_pct, 0)
        INTO v_contract, v_table, v_disc_pct
        FROM contract k
        WHERE k.id = s.contract_id AND k.status = 'ACTIVE'
          AND k.start_date <= v_pickup AND (k.end_date IS NULL OR k.end_date >= v_pickup);
        CONTINUE WHEN v_contract IS NULL;

        IF v_table IS NULL THEN
            SELECT id INTO v_table FROM price_table
            WHERE is_public AND status = 'ACTIVE' AND effective_from <= v_pickup
              AND (effective_to IS NULL OR effective_to >= v_pickup)
            ORDER BY effective_from DESC, id DESC LIMIT 1;
        END IF;
        CONTINUE WHEN v_table IS NULL;

        SELECT volumetric_divisor INTO v_divisor FROM price_table WHERE id = v_table;
        SELECT zone_id INTO v_from FROM ward_catalog WHERE id = s.ward_id;
        SELECT zone_id INTO v_to FROM ward_catalog WHERE id = r.ward;

        v_actual := r.kg * r.qty;
        v_weight := round(greatest(v_actual, round(r.l * r.w * r.h / v_divisor::numeric, 6) * r.qty), 3);
        SELECT base_price INTO v_base FROM price_rate
        WHERE price_table_id = v_table AND from_zone_id = v_from AND to_zone_id = v_to
          AND service_type = r.service::service_type AND v_weight >= weight_from_kg AND v_weight < weight_to_kg;
        CONTINUE WHEN v_base IS NULL;
        v_base := round(v_base);

        v_order := nextval('app_id_seq');
        INSERT INTO shipment_order (
            id, customer_id, contract_id, price_table_id, pickup_ward_id, delivery_ward_id,
            from_zone_id, to_zone_id, created_by, waybill_no, service_type, status,
            pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
            recipient_name, recipient_phone, delivery_address_line, package_count,
            actual_weight_kg, chargeable_weight_kg, cod_amount, shipping_fee, fee_settlement, is_fragile,
            created_at, updated_at
        ) VALUES (
            v_order, s.customer_id, v_contract, v_table, s.ward_id, r.ward,
            v_from, v_to, s.user_id, 'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0'),
            r.service::service_type, r.status::order_status,
            s.contact, s.phone, s.address, v_pickup, r.slot,
            r.recipient, r.phone, r.address, r.qty,
            v_actual, v_weight, 0, v_base, 'SENDER_PAY', r.fragile,
            v_created, v_created + interval '2 days'
        );

        INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg,
                                length_cm, width_cm, height_cm, declared_value)
        VALUES (nextval('app_id_seq'), v_order, r.goods, r.descr, r.qty, r.kg, r.l, r.w, r.h, r.declared);

        INSERT INTO order_fee_line (id, order_id, line_type, description, amount)
        VALUES (nextval('app_id_seq'), v_order, 'BASE', 'Base rate', v_base);

        INSERT INTO order_fee_line (id, order_id, surcharge_id, line_type, description, amount)
        SELECT nextval('app_id_seq'), v_order, f.id, 'SURCHARGE', f.name,
               round(CASE WHEN f.calc_type = 'FIXED' THEN f.value
                          ELSE v_base * f.value / 100 END)
        FROM (SELECT * FROM surcharge WHERE price_table_id = v_table AND is_active ORDER BY code) f
        WHERE COALESCE(NULLIF(f.condition_type, ''), 'ALL') IN ('ALL', 'ALWAYS', r.goods)
           OR (f.condition_type = 'FRAGILE' AND r.fragile);

        SELECT COALESCE(sum(amount), 0) INTO v_extra
        FROM order_fee_line WHERE order_id = v_order AND line_type = 'SURCHARGE';

        v_discount := round((v_base + v_extra) * v_disc_pct / 100);
        UPDATE shipment_order
        SET surcharge_total = v_extra,
            discount_amount = v_discount,
            total_fee = GREATEST(0, v_base + v_extra - v_discount)
        WHERE id = v_order;

        INSERT INTO order_status_history (id, order_id, actor_id, to_status, changed_at)
        VALUES (nextval('app_id_seq'), v_order, s.user_id, 'PENDING'::order_status, v_created);

        INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at)
        VALUES (nextval('app_id_seq'), v_order, v_dsp, 'PENDING'::order_status, 'CONFIRMED'::order_status, v_created + interval '1 hour');

        INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at)
        VALUES (nextval('app_id_seq'), v_order, v_dsp, 'CONFIRMED'::order_status, r.status::order_status, v_created + interval '2 days');
    END LOOP;
END $$;

