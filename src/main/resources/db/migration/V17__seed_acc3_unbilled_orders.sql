-- ACC-3 demo orders left unbilled for invoice preview and issue.
DO $$
DECLARE
    demo record;
    src shipment_order%ROWTYPE;
    new_id bigint;
    completed date;
    today date := (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date;
    marker text;
BEGIN
    FOR demo IN SELECT * FROM (VALUES
        (1, 'CUST-001', 1,  'DELIVERED'),
        (2, 'CUST-001', 3,  'RETURNED'),
        (3, 'CUST-001', 12, 'DELIVERED'),
        (4, 'CUST-001', 35, 'DELIVERED'),
        (5, 'CUST-002', 2,  'DELIVERED'),
        (6, 'CUST-002', 5,  'RETURNED'),
        (7, 'CUST-002', 20, 'DELIVERED'),
        (8, 'CUST-002', 65, 'RETURNED')
    ) AS d(no, customer_code, days_ago, final_status)
    LOOP
        marker := 'ACC-3 unbilled demo V17 #' || demo.no;
        IF EXISTS (SELECT 1 FROM order_status_history WHERE note = marker) THEN
            CONTINUE;
        END IF;

        -- Use an existing demo order's saved route and prices as the template.
        SELECT o.* INTO src
        FROM shipment_order o
        JOIN customer c ON c.id = o.customer_id AND c.customer_type = 'BUSINESS'
        JOIN contract k ON k.id = o.contract_id AND k.customer_id = c.id
        JOIN user_account u ON u.id = o.created_by AND u.customer_id = c.id
        WHERE c.code = demo.customer_code
          AND u.email IN ('sender@kargo.vn', 'sender2@kargo.vn')
          AND o.status IN ('DELIVERED', 'RETURNED') AND o.cod_amount = 0
          AND o.fee_settlement = 'SENDER_PAY' AND o.total_fee > 0
          AND o.price_table_id IS NOT NULL
          AND NOT EXISTS (SELECT 1 FROM invoice_line il WHERE il.order_id = o.id)
        ORDER BY o.id LIMIT 1;
        IF NOT FOUND THEN
            RAISE NOTICE 'ACC-3 unbilled demo % skipped: no matching seed order', demo.no;
            CONTINUE;
        END IF;

        completed := today - demo.days_ago;
        new_id := nextval('app_id_seq');
        INSERT INTO shipment_order (
            id, customer_id, contract_id, price_table_id, pickup_ward_id, delivery_ward_id,
            from_zone_id, to_zone_id, created_by, waybill_no, service_type, status,
            pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
            recipient_name, recipient_phone, delivery_address_line, package_count,
            actual_weight_kg, chargeable_weight_kg, cod_amount, shipping_fee,
            surcharge_total, discount_amount, total_fee, fee_settlement, is_fragile, created_at, updated_at
        ) VALUES (
            new_id, src.customer_id, src.contract_id, src.price_table_id, src.pickup_ward_id,
            src.delivery_ward_id, src.from_zone_id, src.to_zone_id, src.created_by,
            'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0'), src.service_type,
            demo.final_status::order_status, src.pickup_contact, src.pickup_phone, src.pickup_address_line,
            completed - 2, src.pickup_slot, src.recipient_name, src.recipient_phone,
            src.delivery_address_line, src.package_count, src.actual_weight_kg, src.chargeable_weight_kg,
            0, src.shipping_fee, src.surcharge_total, src.discount_amount, src.total_fee,
            'SENDER_PAY', src.is_fragile,
            (completed - 2 + time '08:00') AT TIME ZONE 'Asia/Ho_Chi_Minh',
            (completed + time '12:00') AT TIME ZONE 'Asia/Ho_Chi_Minh'
        );
        INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg,
                                length_cm, width_cm, height_cm, declared_value)
        SELECT nextval('app_id_seq'), new_id, item_type, description, quantity, weight_kg,
               length_cm, width_cm, height_cm, declared_value FROM order_item WHERE order_id = src.id;
        INSERT INTO order_fee_line (id, order_id, surcharge_id, line_type, description, amount)
        SELECT nextval('app_id_seq'), new_id, surcharge_id, line_type, description, amount
        FROM order_fee_line WHERE order_id = src.id;
        INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at, note)
        VALUES
            (nextval('app_id_seq'), new_id, src.created_by, NULL, 'PENDING',
             (completed - 2 + time '08:00') AT TIME ZONE 'Asia/Ho_Chi_Minh', NULL),
            (nextval('app_id_seq'), new_id, src.created_by, 'PENDING', 'CONFIRMED',
             (completed - 2 + time '09:00') AT TIME ZONE 'Asia/Ho_Chi_Minh', NULL),
            (nextval('app_id_seq'), new_id, src.created_by, 'CONFIRMED', demo.final_status::order_status,
             (completed + time '12:00') AT TIME ZONE 'Asia/Ho_Chi_Minh', marker);
    END LOOP;
END $$;
