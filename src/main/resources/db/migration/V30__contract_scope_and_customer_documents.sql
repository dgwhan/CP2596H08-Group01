-- Extend contracts and add contract scope/customer document workflows.
-- customer_type remains the existing PostgreSQL enum; no lookup table is added here.

CREATE TYPE billing_cycle AS ENUM ('WEEKLY', 'BIWEEKLY', 'MONTHLY');
CREATE TYPE verify_status AS ENUM ('PENDING', 'VERIFIED', 'REJECTED');

ALTER TABLE contract
    ADD COLUMN created_by bigint,
    ADD COLUMN reviewed_by bigint,
    ADD COLUMN approved_by bigint,
    ADD COLUMN discount_pct numeric(5,2) NOT NULL DEFAULT 0,
    ADD COLUMN contact_email varchar(150),
    ADD COLUMN payment_term_days smallint NOT NULL DEFAULT 30,
    ADD COLUMN billing_cycle billing_cycle NOT NULL DEFAULT 'MONTHLY',
    ADD COLUMN recon_cycle billing_cycle NOT NULL DEFAULT 'MONTHLY',
    ADD COLUMN credit_limit numeric(18,2) NOT NULL DEFAULT 0,
    ADD COLUMN cod_limit_per_order numeric(18,2),
    ADD COLUMN complaint_deadline_days smallint NOT NULL DEFAULT 7;

-- Backfill required fields for contracts created before V30.
UPDATE contract c
SET created_by = (SELECT id FROM user_account ORDER BY id LIMIT 1)
WHERE created_by IS NULL;

UPDATE contract c
SET contact_email = customer.email
FROM customer
WHERE customer.id = c.customer_id
  AND c.contact_email IS NULL;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM contract WHERE created_by IS NULL) THEN
        RAISE EXCEPTION 'V30 cannot set contract.created_by: no user_account is available for backfill';
    END IF;
    IF EXISTS (SELECT 1 FROM contract WHERE contact_email IS NULL) THEN
        RAISE EXCEPTION 'V30 cannot set contract.contact_email: populate customer.email for existing contracts first';
    END IF;
END $$;

ALTER TABLE contract
    ALTER COLUMN created_by SET NOT NULL,
    ALTER COLUMN contact_email SET NOT NULL,
    ADD CONSTRAINT fk_contract_created_by FOREIGN KEY (created_by) REFERENCES user_account (id),
    ADD CONSTRAINT fk_contract_reviewed_by FOREIGN KEY (reviewed_by) REFERENCES user_account (id),
    ADD CONSTRAINT fk_contract_approved_by FOREIGN KEY (approved_by) REFERENCES user_account (id);

CREATE INDEX ix_contract_created_by ON contract (created_by);
CREATE INDEX ix_contract_reviewed_by ON contract (reviewed_by);
CREATE INDEX ix_contract_approved_by ON contract (approved_by);

CREATE TABLE contract_scope (
    id           bigint        PRIMARY KEY,
    contract_id  bigint        NOT NULL REFERENCES contract (id),
    province_id  bigint        REFERENCES province (id),
    service_type service_type  NOT NULL
);
CREATE INDEX ix_contract_scope_contract ON contract_scope (contract_id);
CREATE INDEX ix_contract_scope_province ON contract_scope (province_id);

CREATE TABLE ward_hub_assignment (
    id       bigint  PRIMARY KEY,
    ward_id  bigint  NOT NULL REFERENCES ward_catalog (id)
);
CREATE INDEX ix_ward_hub_assignment_ward ON ward_hub_assignment (ward_id);

CREATE TABLE profile_change_request (
    id           bigint         PRIMARY KEY,
    customer_id  bigint         NOT NULL REFERENCES customer (id),
    field_name   varchar(50)    NOT NULL,
    old_value    varchar(255),
    new_value    varchar(255)   NOT NULL,
    doc_url      varchar(500),
    status       request_status NOT NULL,
    requested_at timestamptz    NOT NULL,
    reviewed_by  bigint         REFERENCES user_account (id),
    reviewed_at  timestamptz
);
CREATE INDEX ix_profile_change_request_customer ON profile_change_request (customer_id);
CREATE INDEX ix_profile_change_request_status ON profile_change_request (status);

CREATE TABLE business_document (
    id          bigint         PRIMARY KEY,
    customer_id bigint         NOT NULL REFERENCES customer (id),
    doc_type    varchar(30)    NOT NULL,
    file_url    varchar(500)   NOT NULL,
    verify_status verify_status NOT NULL,
    verified_by bigint         REFERENCES user_account (id),
    verified_at timestamptz
);
CREATE INDEX ix_business_document_customer ON business_document (customer_id);
CREATE INDEX ix_business_document_status ON business_document (verify_status);
