-- EXE-4: đơn giao thất bại 1/2 lần, chờ hoàn và đã hoàn.
-- Dispatcher và nhân viên đi chuyến cùng bưu cục với kiện mẫu.
DO $$
DECLARE
    hub_value bigint;
    crew_value bigint;
    actor_value bigint;
    vehicle_value bigint;
    ward_value bigint;
    zone_value bigint;
    template shipment_order%ROWTYPE;
    order_value bigint;
    trip_value bigint;
    stop_value bigint;
    incident_value bigint;
    i integer;
    n integer;
    failures integer;
    happened timestamptz;
    why fail_reason;
BEGIN
    IF EXISTS (SELECT 1 FROM trip WHERE trip_code = 'EXE4-DEMO-1-1') THEN RETURN; END IF;

    SELECT d.hub_id, c.id, u.id INTO hub_value, crew_value, actor_value
    FROM staff_profile d
    JOIN user_account u ON u.id = d.user_id
    JOIN staff_profile c ON c.hub_id = d.hub_id AND c.staff_type IN ('DRIVER', 'DELIVERY')
    WHERE d.staff_type = 'DISPATCHER' AND d.status = 'ACTIVE' AND c.status = 'ACTIVE'
    ORDER BY d.id, c.id LIMIT 1;
    SELECT a.ward_id, w.zone_id INTO ward_value, zone_value
    FROM service_area a JOIN ward_catalog w ON w.id = a.ward_id
    JOIN network_version v ON v.id = a.network_version_id
    WHERE a.hub_id = hub_value AND v.status = 'PUBLISHED'
      AND v.effective_from <= current_date AND w.zone_id IS NOT NULL
    ORDER BY v.version_no DESC, a.ward_id LIMIT 1;
    SELECT o.* INTO template FROM shipment_order o
    WHERE o.price_table_id IS NOT NULL
      AND EXISTS (SELECT 1 FROM order_item item WHERE item.order_id = o.id)
    ORDER BY o.id LIMIT 1;
    IF crew_value IS NULL OR ward_value IS NULL OR template.id IS NULL THEN
        RAISE EXCEPTION 'EXE-4 seed requires a dispatcher, crew, service area and priced order';
    END IF;

    INSERT INTO vehicle (id, hub_id, plate_no, vehicle_type, payload_kg, volume_m3,
                         status, required_license_class)
    VALUES (nextval('app_id_seq'), hub_value, 'EXE4-DEMO', 'Van', 1000, 5, 'AVAILABLE', 'B')
    RETURNING id INTO vehicle_value;

    FOR i IN 1..4 LOOP
        failures := CASE i WHEN 1 THEN 1 WHEN 2 THEN 2 ELSE 3 END;
        order_value := nextval('app_id_seq');
        INSERT INTO shipment_order (
            id, customer_id, contract_id, price_table_id, pickup_ward_id, delivery_ward_id,
            from_zone_id, to_zone_id, created_by, waybill_no, service_type, status, failed_attempts,
            pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
            recipient_name, recipient_phone, delivery_address_line, package_count,
            actual_weight_kg, chargeable_weight_kg, is_fragile, cod_amount, shipping_fee,
            surcharge_total, discount_amount, total_fee, fee_settlement, created_at, updated_at
        ) VALUES (
            order_value, template.customer_id, template.contract_id, template.price_table_id,
            ward_value, ward_value, zone_value, zone_value, template.created_by,
            'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0'), template.service_type,
            (CASE i WHEN 4 THEN 'RETURNED' WHEN 3 THEN 'RETURNING' ELSE 'DELIVERY_FAILED' END)::order_status,
            failures, template.pickup_contact, template.pickup_phone, template.pickup_address_line,
            current_date - 6, template.pickup_slot, 'EXE-4 Demo ' || i, template.recipient_phone,
            template.delivery_address_line, template.package_count, template.actual_weight_kg,
            template.chargeable_weight_kg, template.is_fragile, 150000, template.shipping_fee,
            0, 0, template.shipping_fee, 'SENDER_PAY', now() - interval '6 days', now()
        );
        INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg,
                                length_cm, width_cm, height_cm, declared_value)
        SELECT nextval('app_id_seq'), order_value, item_type, description, quantity, weight_kg,
               length_cm, width_cm, height_cm, declared_value FROM order_item WHERE order_id = template.id;
        INSERT INTO order_fee_line (id, order_id, line_type, description, amount)
        VALUES (nextval('app_id_seq'), order_value, 'BASE', 'Base rate', template.shipping_fee);
        INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at)
        VALUES (nextval('app_id_seq'), order_value, actor_value, 'PICKED_UP', 'IN_TRANSIT',
                now() - interval '6 days');

        FOR n IN 1..failures LOOP
            happened := now() - (5 - n) * interval '1 day';
            why := (CASE n WHEN 1 THEN 'CUSTOMER_UNAVAILABLE'
                           WHEN 2 THEN 'CUSTOMER_UNREACHABLE' ELSE 'WRONG_ADDRESS' END)::fail_reason;
            trip_value := nextval('app_id_seq');
            stop_value := nextval('app_id_seq');
            INSERT INTO trip (id, hub_id, vehicle_id, primary_staff_id, trip_code, trip_type,
                              trip_date, shift_code, status, primary_staff_response, assistant_staff_response)
            VALUES (trip_value, hub_value, vehicle_value, crew_value, 'EXE4-DEMO-' || i || '-' || n,
                    'DELIVERY', happened::date, 'MORNING', 'COMPLETED', 'ACCEPTED', 'ACCEPTED');
            INSERT INTO trip_shipment (id, trip_id, order_id, stop_seq, stop_status)
            VALUES (stop_value, trip_value, order_value, 1, 'SKIPPED');
            INSERT INTO scan_event (id, order_id, hub_id, trip_id, scanned_by, scan_type, scan_result, scanned_at)
            VALUES (nextval('app_id_seq'), order_value, hub_value, trip_value, crew_value, 'HUB_OUT', 'SUCCESS', happened),
                   (nextval('app_id_seq'), order_value, hub_value, NULL, crew_value, 'HUB_IN', 'SUCCESS', happened + interval '2 hours');
            INSERT INTO delivery_attempt (id, order_id, trip_shipment_id, staff_id, attempt_no,
                                          result, fail_reason, attempted_at, recorded_at)
            VALUES (nextval('app_id_seq'), order_value, stop_value, crew_value, n, 'FAILED', why,
                    happened + interval '1 hour', happened + interval '1 hour');
            INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at, note)
            VALUES (nextval('app_id_seq'), order_value, actor_value,
                    (CASE WHEN n = 1 THEN 'IN_TRANSIT' ELSE 'DELIVERY_FAILED' END)::order_status,
                    'OUT_FOR_DELIVERY', happened, 'Demo delivery'),
                   (nextval('app_id_seq'), order_value, actor_value, 'OUT_FOR_DELIVERY',
                    (CASE WHEN n = 3 THEN 'RETURNING' ELSE 'DELIVERY_FAILED' END)::order_status,
                    happened + interval '1 hour', 'Delivery attempt ' || n || ' failed');
            IF n = 3 THEN
                incident_value := nextval('app_id_seq');
                INSERT INTO incident (id, order_id, trip_id, incident_no, incident_type, severity, status, description, created_at)
                VALUES (incident_value, order_value, trip_value, 'INC-' || incident_value, 'DELIVERY_FAILED',
                        'HIGH', 'OPEN', 'EXE-4: third delivery attempt failed', happened + interval '1 hour');
            END IF;
        END LOOP;

        IF i = 4 THEN
            trip_value := nextval('app_id_seq');
            INSERT INTO trip (id, hub_id, vehicle_id, primary_staff_id, trip_code, trip_type,
                              trip_date, shift_code, status, primary_staff_response, assistant_staff_response)
            VALUES (trip_value, hub_value, vehicle_value, crew_value, 'EXE4-DEMO-4-RETURN',
                    'DELIVERY', current_date - 1, 'MORNING', 'COMPLETED', 'ACCEPTED', 'ACCEPTED');
            INSERT INTO trip_shipment (id, trip_id, order_id, stop_seq, stop_status)
            VALUES (nextval('app_id_seq'), trip_value, order_value, 1, 'COMPLETED');
            INSERT INTO scan_event (id, order_id, hub_id, trip_id, scanned_by, scan_type, scan_result, scanned_at)
            VALUES (nextval('app_id_seq'), order_value, hub_value, trip_value, crew_value, 'HUB_OUT', 'SUCCESS', now() - interval '1 day');
            INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at, note)
            VALUES (nextval('app_id_seq'), order_value, actor_value, 'RETURNING', 'RETURNED',
                    now() - interval '1 day' + interval '2 hours', 'Returned to sender; no COD collected');
        END IF;
    END LOOP;
END;
$$;
