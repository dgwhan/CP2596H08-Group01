-- EXE-3 demo: a delivery trip ready to start, with and without COD.
DO $$
DECLARE
    crew_id bigint;
    hub_id_value bigint;
    actor_id bigint;
    vehicle_id_value bigint;
    trip_id_value bigint;
    order_id_value bigint;
    template shipment_order%ROWTYPE;
    i integer;
    cod numeric(18,2);
BEGIN
    IF EXISTS (SELECT 1 FROM trip WHERE trip_code = 'EXE3-DEMO') THEN RETURN; END IF;

    SELECT sp.id, sp.hub_id INTO crew_id, hub_id_value
    FROM staff_profile sp JOIN user_account u ON u.id = sp.user_id
    WHERE u.email = 'delivery@kargo.vn' AND sp.status = 'ACTIVE';
    SELECT id INTO actor_id FROM user_account WHERE email = 'dispatcher@kargo.vn';
    SELECT o.* INTO template FROM shipment_order o
    WHERE o.price_table_id IS NOT NULL ORDER BY o.id LIMIT 1;
    IF crew_id IS NULL OR actor_id IS NULL OR template.id IS NULL THEN
        RAISE EXCEPTION 'EXE-3 seed requires the demo delivery staff, dispatcher and a priced order';
    END IF;

    SELECT id INTO vehicle_id_value FROM vehicle WHERE plate_no = 'EXE3-DEMO';
    IF vehicle_id_value IS NULL THEN
        vehicle_id_value := nextval('app_id_seq');
        INSERT INTO vehicle (id, hub_id, plate_no, vehicle_type, payload_kg, volume_m3,
                             status, required_license_class)
        VALUES (vehicle_id_value, hub_id_value, 'EXE3-DEMO', 'Van', 1000, 5, 'AVAILABLE', 'B');
    END IF;
    trip_id_value := nextval('app_id_seq');
    INSERT INTO trip (id, hub_id, vehicle_id, primary_staff_id, trip_code, trip_type,
                      trip_date, shift_code, status, note)
    VALUES (trip_id_value, hub_id_value, vehicle_id_value, crew_id, 'EXE3-DEMO', 'DELIVERY',
            current_date, 'MORNING', 'ASSIGNED', 'EXE-3 delivery and COD demo');

    FOR i IN 1..3 LOOP
        cod := CASE i WHEN 1 THEN 150000 WHEN 2 THEN 0 ELSE 320000 END;
        order_id_value := nextval('app_id_seq');
        INSERT INTO shipment_order (
            id, customer_id, contract_id, price_table_id, pickup_address_id, pickup_ward_id, delivery_ward_id,
            from_zone_id, to_zone_id, created_by, waybill_no, service_type, status,
            pickup_contact, pickup_phone, pickup_address_line, pickup_date, pickup_slot,
            recipient_name, recipient_phone, delivery_address_line, package_count,
            actual_weight_kg, chargeable_weight_kg, is_fragile, cod_amount, shipping_fee,
            surcharge_total, discount_amount, total_fee, fee_settlement, created_at, updated_at
        ) VALUES (
            order_id_value, template.customer_id, template.contract_id, template.price_table_id,
            template.pickup_address_id, template.pickup_ward_id, template.delivery_ward_id,
            template.from_zone_id, template.to_zone_id, template.created_by,
            'KG' || lpad(nextval('waybill_no_seq')::text, 10, '0'), template.service_type, 'IN_TRANSIT',
            template.pickup_contact, template.pickup_phone, template.pickup_address_line, current_date - 1,
            template.pickup_slot, 'EXE-3 Recipient ' || i, template.recipient_phone, template.delivery_address_line,
            template.package_count, template.actual_weight_kg, template.chargeable_weight_kg, template.is_fragile,
            cod, template.shipping_fee, 0, 0, template.shipping_fee, 'SENDER_PAY', now() - interval '1 day', now()
        );
        INSERT INTO order_item (id, order_id, item_type, description, quantity, weight_kg,
                                length_cm, width_cm, height_cm, declared_value)
        SELECT nextval('app_id_seq'), order_id_value, item_type, description, quantity, weight_kg,
               length_cm, width_cm, height_cm, declared_value FROM order_item WHERE order_id = template.id;
        INSERT INTO order_fee_line (id, order_id, line_type, description, amount)
        VALUES (nextval('app_id_seq'), order_id_value, 'BASE', 'Base rate', template.shipping_fee);
        INSERT INTO order_status_history (id, order_id, actor_id, from_status, to_status, changed_at)
        VALUES (nextval('app_id_seq'), order_id_value, actor_id, 'PICKED_UP', 'IN_TRANSIT', now());
        INSERT INTO trip_shipment (id, trip_id, order_id, stop_seq, stop_status)
        VALUES (nextval('app_id_seq'), trip_id_value, order_id_value, i, 'PENDING');
    END LOOP;
END;
$$;
