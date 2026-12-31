-- ACC-3 demo: payment verification and approved compensation awaiting booking.
DO $$
DECLARE
    demo record;
    invoice_row invoice%ROWTYPE;
    sender_id bigint;
    accountant_id bigint;
    admin_id bigint;
    order_id_demo bigint;
    complaint_id_demo bigint;
    payment_id_demo bigint;
    payment_reference varchar(50);
    payment_amount numeric(18,2);
    payment_day date;
    balance_demo numeric(18,2);
    amount_demo numeric(18,2);
    today date := (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date;
BEGIN
    SELECT id INTO accountant_id FROM user_account WHERE email = 'accountant@kargo.vn';
    SELECT id INTO admin_id FROM user_account WHERE email = 'admin@kargo.vn';
    IF accountant_id IS NULL OR admin_id IS NULL THEN
        RAISE NOTICE 'ACC-3 verification seed skipped: demo accounts missing';
        RETURN;
    END IF;

    FOR demo IN SELECT * FROM (VALUES
        ('ACC3-DEMO-ISSUED',  'DEMO-SLIP-01', 'PENDING',  '10000000-0000-4000-8000-000000000001.png'),
        ('ACC3-DEMO-PARTIAL', 'DEMO-SLIP-02', 'PENDING',  '10000000-0000-4000-8000-000000000002.png'),
        ('ACC3-DEMO-ISSUED',  'DEMO-SLIP-03', 'REJECTED', '10000000-0000-4000-8000-000000000003.png'),
        ('ACC3-DEMO-PAID',    'DEMO-SLIP-04', 'APPROVED', '10000000-0000-4000-8000-000000000004.png')
    ) AS data(invoice_no, reference_no, status_name, document_url)
    LOOP
        SELECT * INTO invoice_row FROM invoice WHERE invoice_no = demo.invoice_no;
        IF NOT FOUND THEN CONTINUE; END IF;
        IF EXISTS (SELECT 1 FROM payment_proof WHERE reference_no = demo.reference_no) THEN CONTINUE; END IF;
        SELECT id INTO sender_id FROM user_account
        WHERE customer_id = invoice_row.customer_id ORDER BY id LIMIT 1;
        IF sender_id IS NULL THEN CONTINUE; END IF;

        balance_demo := invoice_row.total_amount - invoice_row.paid_amount + COALESCE((
            SELECT sum(CASE WHEN direction = 'DECREASE' THEN -amount ELSE amount END)
            FROM adjustment_note WHERE invoice_id = invoice_row.id AND status = 'APPROVED'
        ), 0);
        payment_id_demo := NULL;
        payment_reference := NULL;
        payment_day := today - 2;
        amount_demo := greatest(1, floor(balance_demo / 3));

        IF demo.status_name = 'PENDING' AND (balance_demo <= 0 OR EXISTS (
            SELECT 1 FROM payment_proof WHERE invoice_id = invoice_row.id AND status = 'PENDING'
        )) THEN CONTINUE; END IF;

        IF demo.status_name = 'APPROVED' THEN
            SELECT p.id, p.reference_no, a.amount, (p.paid_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
            INTO payment_id_demo, payment_reference, payment_amount, payment_day
            FROM payment_allocation a JOIN payment p ON p.id = a.payment_id
            WHERE a.invoice_id = invoice_row.id ORDER BY p.paid_at DESC LIMIT 1;
            IF payment_id_demo IS NULL OR payment_reference IS NULL OR EXISTS (
                SELECT 1 FROM payment_proof WHERE bank_reference = upper(payment_reference)
            ) THEN CONTINUE; END IF;
            amount_demo := payment_amount;
        END IF;

        INSERT INTO payment_proof (id, invoice_id, submitted_by, reviewed_by, amount, paid_on,
            reference_no, document_url, status, review_note, created_at, updated_at,
            reviewed_at, payment_id, bank_reference, version)
        VALUES (nextval('app_id_seq'), invoice_row.id, sender_id,
            CASE WHEN demo.status_name <> 'PENDING' THEN accountant_id END,
            amount_demo, payment_day, demo.reference_no, demo.document_url,
            demo.status_name::request_status,
            CASE WHEN demo.status_name = 'REJECTED' THEN 'Transfer not found on bank statement'
                 WHEN demo.status_name = 'APPROVED' THEN 'Demo payment already recorded' END,
            (payment_day + time '09:00') AT TIME ZONE 'Asia/Ho_Chi_Minh',
            (payment_day + time '10:00') AT TIME ZONE 'Asia/Ho_Chi_Minh',
            CASE WHEN demo.status_name <> 'PENDING'
                 THEN (payment_day + time '10:00') AT TIME ZONE 'Asia/Ho_Chi_Minh' END,
            payment_id_demo, upper(payment_reference), 0);
    END LOOP;

    FOR demo IN SELECT * FROM (VALUES
        ('ACC3-DEMO-ISSUED', 'DEMO-COMP-01', 'DAMAGED'),
        ('ACC3-DEMO-PARTIAL', 'DEMO-COMP-02', 'DELAYED')
    ) AS data(invoice_no, complaint_no, complaint_type_name)
    LOOP
        IF EXISTS (SELECT 1 FROM complaint WHERE complaint_no = demo.complaint_no) THEN CONTINUE; END IF;
        SELECT * INTO invoice_row FROM invoice WHERE invoice_no = demo.invoice_no;
        IF NOT FOUND THEN CONTINUE; END IF;
        SELECT order_id INTO order_id_demo FROM invoice_line
        WHERE invoice_id = invoice_row.id ORDER BY id LIMIT 1;
        SELECT id INTO sender_id FROM user_account
        WHERE customer_id = invoice_row.customer_id ORDER BY id LIMIT 1;
        balance_demo := invoice_row.total_amount - invoice_row.paid_amount + COALESCE((
            SELECT sum(CASE WHEN direction = 'DECREASE' THEN -amount ELSE amount END)
            FROM adjustment_note WHERE invoice_id = invoice_row.id AND status = 'APPROVED'
        ), 0);
        IF order_id_demo IS NULL OR sender_id IS NULL OR balance_demo < 2 THEN CONTINUE; END IF;
        amount_demo := least(25000, floor(balance_demo / 4));
        complaint_id_demo := nextval('app_id_seq');
        INSERT INTO complaint (id, order_id, created_by, complaint_no, complaint_type,
                               description, claim_amount, status, created_at)
        VALUES (complaint_id_demo, order_id_demo, sender_id, demo.complaint_no,
            demo.complaint_type_name::complaint_type, 'ACC-3 demo approved compensation',
            amount_demo, 'RESOLVED', now() - interval '3 days');
        INSERT INTO complaint_history (id, complaint_id, actor_id, complaint_action, note, created_at)
        VALUES (nextval('app_id_seq'), complaint_id_demo, admin_id, 'RESOLVED',
            'Compensation approved for invoice adjustment', now() - interval '2 days');
        INSERT INTO compensation (id, complaint_id, approved_by, method, amount, status)
        VALUES (nextval('app_id_seq'), complaint_id_demo, admin_id, 'DISCOUNT', amount_demo, 'APPROVED');
    END LOOP;
END $$;
