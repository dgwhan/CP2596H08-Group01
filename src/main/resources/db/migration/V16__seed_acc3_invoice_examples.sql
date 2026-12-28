-- ACC-3 demo invoices. Keep the V15 unbilled orders available for issuing.
DO $$
DECLARE
    demo record;
    src shipment_order%ROWTYPE;
    actor bigint;
    invoice_id_new bigint;
    order_id_new bigint;
    payment_id_new bigint;
    order_ids bigint[];
    subtotal_new numeric(18,2);
    discount_new numeric(18,2);
    total_new numeric(18,2);
    adjustment_new numeric(18,2);
    paid_new numeric(18,2);
    issue_day date;
    done_day date;
    today date := (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date;
    n integer;
BEGIN
    SELECT id INTO actor FROM user_account WHERE email = 'accountant@kargo.vn';
    IF actor IS NULL THEN
        RAISE NOTICE 'ACC-3 demo skipped: seeded accountant is missing';
        RETURN;
    END IF;

    FOR demo IN SELECT * FROM (VALUES
        ('ACC3-DEMO-ISSUED', 'CUST-001', 45, 'ISSUED'),
        ('ACC3-DEMO-PARTIAL', 'CUST-002', 20, 'PARTIALLY_PAID'),
        ('ACC3-DEMO-PAID', 'CUST-001', 65, 'PAID')
    ) AS d(invoice_no, customer_code, days_ago, invoice_status_name)
    LOOP
        IF EXISTS (SELECT 1 FROM invoice WHERE invoice_no = demo.invoice_no) THEN
            CONTINUE;
        END IF;

        -- Copy only the known demo sender's completed, non-COD contract orders.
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
        ORDER BY o.id LIMIT 1;
        IF NOT FOUND THEN
            RAISE NOTICE 'ACC-3 demo % skipped: no matching seed order', demo.invoice_no;
            CONTINUE;
        END IF;

        issue_day := today - demo.days_ago;
        done_day := issue_day - 2;
        order_ids := ARRAY[]::bigint[];
        FOR n IN 1..2 LOOP
            order_id_new := nextval('app_id_seq');
            INSERT INTO shipment_order (
                id, customer_id, contract_id, price_table_id, pickup_ward_id, delivery_ward_id,
                from_zone_id, to_zone_id, created_by, waybill_no, service_type, status,
                pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
                recipient_name, recipient_phone, delivery_address_line, package_count,
                actual_weight_kg, chargeable_weight_kg, cod_amount, shipping_fee,
                surcharge_total, discount_amount, total_fee, fee_settlement, is_fragile, created_at, updated_at
            ) VALUES (
                order_id_new, src.customer_id, src.contract_id, src.price_table_id,
                src.pickup_ward_id, src.delivery_ward_id, src.from_zone_id, src.to_zone_id,
                src.created_by, 'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0'),
                src.service_type, src.status, src.pickup_contact, src.pickup_phone,
                src.pickup_address_line, done_day - 2, src.pickup_slot, src.recipient_name,
                src.recipient_phone, src.delivery_address_line, src.package_count,
                src.actual_weight_kg, src.chargeable_weight_kg, 0, src.shipping_fee,
                src.surcharge_total, src.discount_amount, src.total_fee, 'SENDER_PAY', src.is_fragile,
                (done_day - 2 + time '08:00') AT TIME ZONE 'Asia/Ho_Chi_Minh',
                (done_day + time '12:00') AT TIME ZONE 'Asia/Ho_Chi_Minh'
            );
            INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg,
                                    length_cm, width_cm, height_cm, declared_value)
            SELECT nextval('app_id_seq'), order_id_new, item_type, description, quantity, weight_kg,
                   length_cm, width_cm, height_cm, declared_value FROM order_item WHERE order_id = src.id;
            INSERT INTO order_fee_line (id, order_id, surcharge_id, line_type, description, amount)
            SELECT nextval('app_id_seq'), order_id_new, surcharge_id, line_type, description, amount
            FROM order_fee_line WHERE order_id = src.id;
            INSERT INTO order_status_history (id, order_id, actor_id, to_status, changed_at)
            VALUES (nextval('app_id_seq'), order_id_new, actor, src.status,
                    (done_day + time '12:00') AT TIME ZONE 'Asia/Ho_Chi_Minh');
            order_ids := array_append(order_ids, order_id_new);
        END LOOP;

        subtotal_new := 2 * (src.shipping_fee + src.surcharge_total);
        discount_new := 2 * src.discount_amount;
        total_new := 2 * src.total_fee;
        adjustment_new := least(5000, round(total_new / 4));
        paid_new := CASE demo.invoice_status_name
            WHEN 'PAID' THEN total_new - adjustment_new
            WHEN 'PARTIALLY_PAID' THEN round((total_new + adjustment_new) / 2)
            ELSE 0 END;
        invoice_id_new := nextval('app_id_seq');
        INSERT INTO invoice (id, customer_id, contract_id, issued_by, invoice_no, source_type,
            period_from, period_to, issue_date, due_date, subtotal, discount_total,
            compensation_deduct, total_amount, paid_amount, status)
        SELECT invoice_id_new, src.customer_id, src.contract_id, actor, demo.invoice_no, 'ORDER',
            date_trunc('month', done_day)::date, issue_day, issue_day, issue_day + k.payment_term_days,
            subtotal_new, discount_new, 0, total_new, paid_new, demo.invoice_status_name::invoice_status
        FROM contract k WHERE k.id = src.contract_id;
        FOREACH order_id_new IN ARRAY order_ids LOOP
            INSERT INTO invoice_line (id, invoice_id, order_id, fee_amount, surcharge_amount, discount_amount, line_total)
            SELECT nextval('app_id_seq'), invoice_id_new, id, shipping_fee, surcharge_total, discount_amount, total_fee
            FROM shipment_order WHERE id = order_id_new;
        END LOOP;

        IF demo.invoice_status_name <> 'ISSUED' THEN
            INSERT INTO adjustment_note (id, invoice_id, created_by, approved_by, direction, amount,
                                         reason, document_url, status, created_at)
            VALUES (nextval('app_id_seq'), invoice_id_new, actor, actor,
                    CASE WHEN demo.invoice_status_name = 'PAID' THEN 'DECREASE'::adjustment_direction
                         ELSE 'INCREASE'::adjustment_direction END,
                    adjustment_new, 'ACC-3 demo adjustment', 'https://example.invalid/acc3/adjustment',
                    'APPROVED', (issue_day + 1 + time '09:00') AT TIME ZONE 'Asia/Ho_Chi_Minh');
            payment_id_new := nextval('app_id_seq');
            INSERT INTO payment (id, customer_id, recorded_by, amount, paid_at, method, reference_no, document_url)
            VALUES (payment_id_new, src.customer_id, actor, paid_new,
                    (issue_day + 2 + time '10:00') AT TIME ZONE 'Asia/Ho_Chi_Minh',
                    'BANK_TRANSFER', demo.invoice_no, 'https://example.invalid/acc3/payment');
            INSERT INTO payment_allocation (id, payment_id, invoice_id, amount)
            VALUES (nextval('app_id_seq'), payment_id_new, invoice_id_new, paid_new);
        END IF;
    END LOOP;
END $$;
