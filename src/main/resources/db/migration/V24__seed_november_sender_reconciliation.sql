-- Seed November 2026 reconciliation activity for every active demo Sender account.
-- Individual customers use the public price table through an active monthly demo contract.
DO $$
DECLARE
    v_admin_id bigint;
    v_dispatcher_id bigint;
    v_staff_id bigint;
    v_accountant_id bigint;
    v_remittance_id bigint;
    v_statement_id bigint;
    v_order_id bigint;
    v_contract_id bigint;
    v_period_from date;
    v_period_to date;
    v_template shipment_order%ROWTYPE;
    v_cod numeric(18,2);
    v_order_time timestamptz := TIMESTAMPTZ '2026-11-30 10:00:00+07';
    r record;
BEGIN
    SELECT id INTO v_admin_id FROM user_account WHERE email = 'admin@kargo.vn';
    SELECT id INTO v_dispatcher_id FROM user_account WHERE email = 'dispatcher@kargo.vn';
    SELECT id INTO v_accountant_id FROM user_account WHERE email = 'accountant@kargo.vn';
    SELECT sp.id INTO v_staff_id
    FROM staff_profile sp JOIN user_account ua ON ua.id = sp.user_id
    WHERE ua.email = 'delivery@kargo.vn' AND sp.status = 'ACTIVE';

    IF v_admin_id IS NULL OR v_dispatcher_id IS NULL OR v_accountant_id IS NULL OR v_staff_id IS NULL THEN
        RAISE EXCEPTION 'November Sender reconciliation seed requires the existing admin, dispatcher, accountant, and delivery accounts';
    END IF;

    -- The individual Sender examples have no contract yet. Give each an active
    -- monthly contract using the public tariff so ACC-4 can reconcile them.
    INSERT INTO contract (id, customer_id, contract_no, start_date, end_date, status, signed_at,
                          price_table_id, created_by, contact_email, recon_cycle, note)
    SELECT nextval('app_id_seq'), c.id, 'HD-ACC4-' || c.code || '-2026',
           DATE '2026-01-01', DATE '2026-12-31', 'ACTIVE',
           TIMESTAMPTZ '2026-01-01 09:00:00+07', pt.id, v_admin_id, c.email, 'MONTHLY',
           'Demo contract for November Sender reconciliation'
    FROM customer c
    CROSS JOIN LATERAL (
        SELECT id FROM price_table
        WHERE code = 'PT-2026-STD' AND status = 'ACTIVE'
          AND effective_from <= DATE '2026-11-30'
          AND (effective_to IS NULL OR effective_to >= DATE '2026-11-01')
        ORDER BY effective_from DESC, id DESC LIMIT 1
    ) pt
    WHERE c.code IN ('C11', 'CUS-TEST-21')
      AND c.status = 'ACTIVE'
      AND NOT EXISTS (SELECT 1 FROM contract k WHERE k.customer_id = c.id AND k.status = 'ACTIVE'
                      AND k.start_date <= DATE '2026-11-30'
                      AND (k.end_date IS NULL OR k.end_date >= DATE '2026-11-01'))
      AND NOT EXISTS (SELECT 1 FROM contract k WHERE k.contract_no = 'HD-ACC4-' || c.code || '-2026');

    UPDATE customer c
       SET contract_id = k.id
      FROM contract k
     WHERE c.code IN ('C11', 'CUS-TEST-21')
       AND k.customer_id = c.id
       AND k.contract_no = 'HD-ACC4-' || c.code || '-2026';

    INSERT INTO bank_account (id, customer_id, bank_name, account_number, account_holder, is_default, is_active)
    SELECT nextval('app_id_seq'), c.id, 'Vietcombank', '000000000021', upper(c.name), TRUE, TRUE
    FROM customer c
    WHERE c.code = 'CUS-TEST-21'
      AND NOT EXISTS (SELECT 1 FROM bank_account b WHERE b.customer_id = c.id AND b.is_default AND b.is_active);
    UPDATE customer c
       SET bank_account_id = b.id
      FROM bank_account b
     WHERE c.code = 'CUS-TEST-21' AND b.customer_id = c.id AND b.is_default AND b.is_active;

    -- One historical COD delivery per active Sender account that has an active
    -- contract: CUST-001, CUST-002, C10, C11, and CUS-TEST-21.
    FOR r IN
        SELECT c.id AS customer_id, c.code, c.contract_id, u.id AS sender_user_id
        FROM customer c
        JOIN contract k ON k.id = c.contract_id AND k.status = 'ACTIVE'
        JOIN user_account u ON u.customer_id = c.id AND u.status = 'ACTIVE'
        JOIN role ro ON ro.id = u.role_id AND ro.code = 'SENDER'
        WHERE c.code IN ('CUST-001', 'CUST-002', 'C10', 'C11', 'CUS-TEST-21')
          AND c.status = 'ACTIVE'
        ORDER BY c.code
    LOOP
        IF EXISTS (SELECT 1 FROM shipment_order WHERE waybill_no LIKE 'A4NOV%' AND customer_id = r.customer_id) THEN
            CONTINUE;
        END IF;

        SELECT o.* INTO v_template
        FROM shipment_order o
        WHERE o.customer_id = r.customer_id AND o.price_table_id IS NOT NULL
        ORDER BY o.id LIMIT 1;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'No priced order is available to seed November activity for Sender %', r.code;
        END IF;

        v_cod := 300000 + mod(r.customer_id, 5) * 50000;
        v_order_id := nextval('app_id_seq');
        INSERT INTO shipment_order (
            id, customer_id, contract_id, price_table_id, pickup_address_id, pickup_ward_id, delivery_ward_id,
            from_zone_id, to_zone_id, created_by, delivered_by, waybill_no, service_type, status,
            pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
            recipient_name, recipient_phone, delivery_address_line, package_count,
            actual_weight_kg, chargeable_weight_kg, is_fragile, cod_amount, shipping_fee,
            surcharge_total, discount_amount, total_fee, fee_settlement, created_at, updated_at
        ) VALUES (
            v_order_id, r.customer_id, r.contract_id, v_template.price_table_id,
            v_template.pickup_address_id, v_template.pickup_ward_id, v_template.delivery_ward_id,
            v_template.from_zone_id, v_template.to_zone_id, r.sender_user_id, v_staff_id,
            'A4NOV' || lpad(nextval('waybill_no_seq')::text, 10, '0'), v_template.service_type, 'DELIVERED',
            v_template.pickup_contact, v_template.pickup_phone, v_template.pickup_address_line,
            DATE '2026-11-30', v_template.pickup_slot, v_template.recipient_name,
            v_template.recipient_phone, v_template.delivery_address_line, v_template.package_count,
            v_template.actual_weight_kg, v_template.chargeable_weight_kg, v_template.is_fragile,
            v_cod, v_template.shipping_fee, v_template.surcharge_total, v_template.discount_amount,
            v_template.total_fee, 'SENDER_PAY', v_order_time - INTERVAL '2 hours', v_order_time
        );

        INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg,
                                length_cm, width_cm, height_cm, declared_value)
        SELECT nextval('app_id_seq'), v_order_id, item_type, description, quantity, weight_kg,
               length_cm, width_cm, height_cm, declared_value
        FROM order_item WHERE order_id = v_template.id;

        INSERT INTO order_fee_line (id, order_id, surcharge_id, line_type, description, amount)
        SELECT nextval('app_id_seq'), v_order_id, surcharge_id, line_type, description, amount
        FROM order_fee_line WHERE order_id = v_template.id;

        INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at)
        VALUES (nextval('app_id_seq'), v_order_id, v_dispatcher_id, 'CONFIRMED', 'DELIVERED', v_order_time);
    END LOOP;

    IF EXISTS (SELECT 1 FROM shipment_order WHERE waybill_no LIKE 'A4NOV%') THEN
        SELECT id INTO v_remittance_id FROM cod_remittance WHERE remittance_no = 'ACC4-NOV-2026';
        IF v_remittance_id IS NULL THEN
            v_remittance_id := nextval('app_id_seq');
            INSERT INTO cod_remittance (id, staff_id, received_by, remittance_no, business_date,
                                        expected_total, received_total, diff_amount, received_at)
            SELECT v_remittance_id, v_staff_id, v_accountant_id, 'ACC4-NOV-2026', DATE '2026-11-30',
                   sum(o.cod_amount), sum(o.cod_amount), 0, v_order_time + INTERVAL '2 hours'
            FROM shipment_order o WHERE o.waybill_no LIKE 'A4NOV%';
        END IF;

        INSERT INTO cod_collection (id, order_id, staff_id, remittance_id, expected_amount,
                                    collected_amount, diff_amount, status, collected_at)
        SELECT nextval('app_id_seq'), o.id, v_staff_id, v_remittance_id, o.cod_amount,
               o.cod_amount, 0, 'REMITTED', o.updated_at
        FROM shipment_order o
        WHERE o.waybill_no LIKE 'A4NOV%'
          AND NOT EXISTS (SELECT 1 FROM cod_collection cc WHERE cc.order_id = o.id);
    END IF;

    -- Reuse November drafts already created by the application; otherwise add
    -- the missing draft for an active Sender contract.
    FOR r IN
        SELECT c.id AS customer_id, c.contract_id, c.bank_account_id,
               greatest(k.start_date, DATE '2026-11-01') AS period_from,
               least(coalesce(k.end_date, DATE '2026-11-30'), DATE '2026-11-30') AS period_to
        FROM customer c JOIN contract k ON k.id = c.contract_id
        WHERE c.code IN ('CUST-001', 'CUST-002', 'C10', 'C11', 'CUS-TEST-21')
          AND c.status = 'ACTIVE' AND k.status = 'ACTIVE'
          AND k.start_date <= DATE '2026-11-30'
          AND (k.end_date IS NULL OR k.end_date >= DATE '2026-11-01')
    LOOP
        SELECT s.id INTO v_statement_id
        FROM reconciliation_statement s
        WHERE s.customer_id = r.customer_id AND s.contract_id = r.contract_id
          AND s.period_from <= r.period_to AND s.period_to >= r.period_from
          AND s.status = 'DRAFT'
        ORDER BY s.id DESC LIMIT 1;

        IF v_statement_id IS NULL THEN
            IF EXISTS (SELECT 1 FROM reconciliation_statement s
                       WHERE s.customer_id = r.customer_id
                         AND s.period_from <= r.period_to AND s.period_to >= r.period_from) THEN
                CONTINUE;
            END IF;
            v_statement_id := nextval('app_id_seq');
            INSERT INTO reconciliation_statement (id, customer_id, contract_id, bank_account_id,
                                                  period_from, period_to, total_cod, total_fee,
                                                  net_payable, status)
            VALUES (v_statement_id, r.customer_id, r.contract_id, r.bank_account_id,
                    r.period_from, r.period_to, 0, 0, 0, 'DRAFT');
        END IF;

        INSERT INTO statement_line (id, statement_id, order_id, cod_collection_id, line_type, amount, note)
        SELECT nextval('app_id_seq'), v_statement_id, o.id, cc.id, 'COD', cc.collected_amount, 'November demo COD'
        FROM shipment_order o JOIN cod_collection cc ON cc.order_id = o.id
        WHERE o.waybill_no LIKE 'A4NOV%' AND o.customer_id = r.customer_id
          AND o.contract_id = r.contract_id AND cc.status = 'REMITTED'
          AND NOT EXISTS (SELECT 1 FROM statement_line sl
                          WHERE sl.statement_id = v_statement_id AND sl.order_id = o.id AND sl.line_type = 'COD');

        INSERT INTO statement_line (id, statement_id, order_id, cod_collection_id, line_type, amount, note)
        SELECT nextval('app_id_seq'), v_statement_id, o.id, cc.id, 'DELIVERY_FEE', -o.total_fee, 'November demo delivery fee'
        FROM shipment_order o JOIN cod_collection cc ON cc.order_id = o.id
        WHERE o.waybill_no LIKE 'A4NOV%' AND o.customer_id = r.customer_id
          AND o.contract_id = r.contract_id AND cc.status = 'REMITTED'
          AND NOT EXISTS (SELECT 1 FROM statement_line sl
                          WHERE sl.statement_id = v_statement_id AND sl.order_id = o.id AND sl.line_type = 'DELIVERY_FEE');

        UPDATE reconciliation_statement s
           SET total_cod = COALESCE((SELECT sum(sl.amount) FROM statement_line sl
                                     WHERE sl.statement_id = v_statement_id AND sl.line_type = 'COD'), 0),
               total_fee = -COALESCE((SELECT sum(sl.amount) FROM statement_line sl
                                      WHERE sl.statement_id = v_statement_id
                                        AND sl.line_type IN ('DELIVERY_FEE', 'RETURN_FEE')), 0),
               net_payable = COALESCE((SELECT sum(sl.amount) FROM statement_line sl
                                       WHERE sl.statement_id = v_statement_id), 0)
         WHERE s.id = v_statement_id AND s.status = 'DRAFT';
    END LOOP;
END;
$$;
