-- Demo bank account change requests for the Accountant review screens.
DO $$
DECLARE
    demo record;
    customer_id_demo bigint;
    sender_id bigint;
    reviewer_id bigint;
    account_row bank_account%ROWTYPE;
    current_fields jsonb;
    requested_fields jsonb;
    submitted_at timestamptz;
BEGIN
    SELECT id INTO reviewer_id FROM user_account WHERE email = 'accountant@kargo.vn';
    IF reviewer_id IS NULL THEN RETURN; END IF;

    FOR demo IN SELECT * FROM (VALUES
        ('CUST-001', 'BANK-DEMO-APPROVED', 'APPROVED', 'Vietcombank', '0111000123456', 10, 9),
        ('CUST-002', 'BANK-DEMO-REJECTED', 'REJECTED', 'Techcombank', '19035678909999', 8, 7),
        ('CUST-001', 'BANK-DEMO-PENDING-01', 'PENDING', 'BIDV', '1234567890123', 2, NULL),
        ('CUST-002', 'BANK-DEMO-PENDING-02', 'PENDING', 'ACB', '9876543210987', 1, NULL)
    ) AS data(customer_code, marker, status_name, bank_name, account_number, days_ago, review_days_ago)
    LOOP
        IF EXISTS (SELECT 1 FROM change_request WHERE reason = demo.marker) THEN CONTINUE; END IF;
        SELECT id INTO customer_id_demo FROM customer WHERE code = demo.customer_code;
        IF customer_id_demo IS NULL THEN CONTINUE; END IF;
        SELECT id INTO sender_id FROM user_account WHERE customer_id = customer_id_demo ORDER BY id LIMIT 1;
        SELECT * INTO account_row FROM bank_account
        WHERE customer_id = customer_id_demo AND is_default ORDER BY id LIMIT 1;
        IF sender_id IS NULL OR account_row.id IS NULL THEN CONTINUE; END IF;
        IF demo.status_name = 'PENDING' AND EXISTS (
            SELECT 1 FROM change_request WHERE customer_id = customer_id_demo
              AND entity_type = 'BANK_ACCOUNT' AND status = 'PENDING'
        ) THEN CONTINUE; END IF;

        current_fields := jsonb_build_object('bankName', account_row.bank_name,
            'accountNumber', account_row.account_number, 'accountHolder', account_row.account_holder);
        requested_fields := jsonb_build_object('bankName', demo.bank_name,
            'accountNumber', demo.account_number, 'accountHolder', account_row.account_holder);
        -- The approved history describes the account currently in use.
        IF demo.status_name = 'APPROVED' THEN
            current_fields := jsonb_build_object('bankName', 'BIDV', 'accountNumber', '1234500000000',
                'accountHolder', account_row.account_holder);
            requested_fields := jsonb_build_object('bankName', account_row.bank_name,
                'accountNumber', account_row.account_number, 'accountHolder', account_row.account_holder);
        END IF;
        submitted_at := now() - make_interval(days => demo.days_ago);
        INSERT INTO change_request (id, customer_id, entity_type, entity_id, old_value, new_value,
            reason, status, requested_by, reviewed_by, reviewed_at, review_note, created_at, updated_at)
        VALUES (nextval('app_id_seq'), customer_id_demo, 'BANK_ACCOUNT', customer_id_demo, current_fields,
            jsonb_build_object('fields', requested_fields, 'file', '10000000-0000-4000-8000-000000000001.png'),
            demo.marker, demo.status_name::change_request_status, sender_id,
            CASE WHEN demo.review_days_ago IS NOT NULL THEN reviewer_id END,
            CASE WHEN demo.review_days_ago IS NOT NULL THEN now() - make_interval(days => demo.review_days_ago) END,
            CASE WHEN demo.status_name = 'APPROVED' THEN 'Account details confirmed'
                 WHEN demo.status_name = 'REJECTED' THEN 'Account number does not match the document' END,
            submitted_at, now());
    END LOOP;
END $$;
