-- ACC-4 demo staff COD, tied only to the existing driver and delivery accounts.
DO $$
DECLARE
    v_driver_id bigint;
    v_delivery_id bigint;
    v_sender_id bigint;
    v_dispatcher_id bigint;
    v_template shipment_order%ROWTYPE;
    v_order_id bigint;
    v_staff_id bigint;
    v_hub_id bigint;
    v_trip_id bigint;
    v_trip_shipment_id bigint;
    v_stop_seq smallint;
    v_customer_id bigint;
    v_cod numeric(18,2);
    v_collected_at timestamptz;
    v_trip_code varchar(30);
    v_work_date date;
    v_attempt_no smallint;
    r record;
    i integer;
BEGIN
    SELECT sp.id INTO v_driver_id
    FROM staff_profile sp JOIN user_account ua ON ua.id = sp.user_id
    WHERE ua.email = 'driver@kargo.vn' AND sp.status = 'ACTIVE';
    SELECT sp.id INTO v_delivery_id
    FROM staff_profile sp JOIN user_account ua ON ua.id = sp.user_id
    WHERE ua.email = 'delivery@kargo.vn' AND sp.status = 'ACTIVE';
    SELECT customer_id INTO v_sender_id FROM user_account WHERE email = 'sender@kargo.vn';
    SELECT id INTO v_dispatcher_id FROM user_account WHERE email = 'dispatcher@kargo.vn';
    IF v_driver_id IS NULL OR v_delivery_id IS NULL OR v_sender_id IS NULL OR v_dispatcher_id IS NULL THEN
        RAISE EXCEPTION 'ACC-4 staff COD seed requires the existing driver, delivery, sender, and dispatcher accounts';
    END IF;

    SELECT o.* INTO v_template
    FROM shipment_order o
    WHERE o.customer_id = v_sender_id AND o.price_table_id IS NOT NULL
    ORDER BY o.id LIMIT 1;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'ACC-4 staff COD seed could not find an existing priced sender order';
    END IF;
    v_customer_id := v_sender_id;

    IF NOT EXISTS (SELECT 1 FROM shipment_order WHERE waybill_no LIKE 'A4D%') THEN
        FOR i IN 1..21 LOOP
            v_staff_id := CASE WHEN mod(i, 2) = 0 THEN v_driver_id ELSE v_delivery_id END;
            v_cod := 250000 + mod(i, 4) * 50000;
            v_collected_at := ((current_date - CASE WHEN i = 2 THEN 1 ELSE 0 END) + time '09:00')
                              AT TIME ZONE 'Asia/Ho_Chi_Minh';

            v_order_id := nextval('app_id_seq');
            INSERT INTO shipment_order (
                id, customer_id, contract_id, price_table_id, pickup_address_id, pickup_ward_id, delivery_ward_id,
                from_zone_id, to_zone_id, created_by, delivered_by, waybill_no, service_type, status,
                pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
                recipient_name, recipient_phone, delivery_address_line, package_count,
                actual_weight_kg, chargeable_weight_kg, is_fragile, cod_amount, shipping_fee,
                surcharge_total, discount_amount, total_fee, fee_settlement, created_at, updated_at
            ) VALUES (
                v_order_id, v_template.customer_id, v_template.contract_id, v_template.price_table_id,
                v_template.pickup_address_id, v_template.pickup_ward_id, v_template.delivery_ward_id,
                v_template.from_zone_id, v_template.to_zone_id, v_template.created_by, v_staff_id,
                'A4D' || lpad(nextval('waybill_no_seq')::text, 10, '0'), v_template.service_type, 'DELIVERED',
                v_template.pickup_contact, v_template.pickup_phone, v_template.pickup_address_line,
                current_date - 2, v_template.pickup_slot, v_template.recipient_name, v_template.recipient_phone,
                v_template.delivery_address_line, v_template.package_count, v_template.actual_weight_kg,
                v_template.chargeable_weight_kg, v_template.is_fragile, v_cod, v_template.shipping_fee,
                v_template.surcharge_total, v_template.discount_amount, v_template.total_fee,
                'SENDER_PAY', v_collected_at - interval '2 hours', v_collected_at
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
            VALUES (nextval('app_id_seq'), v_order_id, v_dispatcher_id, 'CONFIRMED', 'DELIVERED', v_collected_at);
            INSERT INTO cod_collection (id, order_id, staff_id, expected_amount, collected_amount,
                                        diff_amount, status, collected_at)
            VALUES (nextval('app_id_seq'), v_order_id, v_staff_id, v_cod, v_cod, 0, 'PENDING', v_collected_at);
        END LOOP;
    END IF;

    -- Reconcile payroll activity for this demo seed, including COD orders that already existed.
    FOR r IN
        SELECT o.id AS order_id, cc.staff_id,
               cc.collected_at,
               cast(cc.collected_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date) AS work_date
        FROM shipment_order o
        JOIN cod_collection cc ON cc.order_id = o.id
        WHERE o.waybill_no LIKE 'A4D%'
          AND o.status = 'DELIVERED'
          AND cc.staff_id IN (v_driver_id, v_delivery_id)
    LOOP
        UPDATE shipment_order SET delivered_by = r.staff_id WHERE id = r.order_id;
        v_trip_code := 'A4D-' || r.staff_id || '-' || to_char(r.work_date, 'YYYYMMDD');
        SELECT id INTO v_trip_id FROM trip WHERE trip_code = v_trip_code;
        IF v_trip_id IS NULL THEN
            SELECT hub_id INTO v_hub_id FROM staff_profile WHERE id = r.staff_id;
            v_trip_id := nextval('app_id_seq');
            INSERT INTO trip (id, hub_id, primary_staff_id, trip_code, trip_type, trip_date, shift_code, status)
            VALUES (v_trip_id, v_hub_id, r.staff_id, v_trip_code, 'DELIVERY', r.work_date, 'DAY', 'COMPLETED');
        END IF;

        SELECT id INTO v_trip_shipment_id FROM trip_shipment WHERE order_id = r.order_id LIMIT 1;
        IF v_trip_shipment_id IS NULL THEN
            SELECT (COALESCE(MAX(stop_seq), 0) + 1)::smallint INTO v_stop_seq
            FROM trip_shipment WHERE trip_id = v_trip_id;
            v_trip_shipment_id := nextval('app_id_seq');
            INSERT INTO trip_shipment (id, trip_id, order_id, stop_seq, stop_status)
            VALUES (v_trip_shipment_id, v_trip_id, r.order_id, v_stop_seq, 'COMPLETED');
        END IF;

        IF NOT EXISTS (SELECT 1 FROM delivery_attempt WHERE order_id = r.order_id AND result = 'SUCCESS') THEN
            SELECT (COALESCE(MAX(attempt_no), 0) + 1)::smallint INTO v_attempt_no
            FROM delivery_attempt WHERE order_id = r.order_id;
            INSERT INTO delivery_attempt (id, order_id, trip_shipment_id, staff_id, attempt_no,
                                          result, is_objective_fault, attempted_at)
            VALUES (nextval('app_id_seq'), r.order_id, v_trip_shipment_id, r.staff_id,
                    v_attempt_no, 'SUCCESS', false, r.collected_at);
        END IF;
    END LOOP;
END;
$$;
