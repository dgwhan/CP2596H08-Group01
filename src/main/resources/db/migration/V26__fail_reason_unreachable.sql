-- EXE-4: giao thất bại vì không liên lạc được người nhận
ALTER TYPE fail_reason ADD VALUE IF NOT EXISTS 'CUSTOMER_UNREACHABLE' AFTER 'CUSTOMER_UNAVAILABLE';
