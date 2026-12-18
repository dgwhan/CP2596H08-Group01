-- =====================================================================
-- V4__customer_contract.sql
-- Module: Customers, contracts, bank accounts, sender accounts, pickup addresses & change requests
-- =====================================================================

CREATE TYPE customer_type         AS ENUM ('INDIVIDUAL', 'BUSINESS');
CREATE TYPE customer_status       AS ENUM ('PENDING', 'ACTIVE', 'SUSPENDED', 'TERMINATED');
CREATE TYPE contract_status       AS ENUM ('DRAFT', 'ACTIVE', 'EXPIRED', 'TERMINATED');
CREATE TYPE appendix_status       AS ENUM ('DRAFT', 'ACTIVE', 'EXPIRED', 'CANCELLED');
CREATE TYPE change_request_status AS ENUM ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED');
CREATE TYPE billing_cycle         AS ENUM ('WEEKLY', 'MONTHLY');
CREATE TYPE verify_status         AS ENUM ('PENDING', 'VERIFIED', 'REJECTED');

CREATE TABLE customer (
    id                  bigint           PRIMARY KEY,
    code                varchar(20)      NOT NULL,
    customer_type       customer_type    NOT NULL,
    name                varchar(150)     NOT NULL,
    tax_code            varchar(20),
    email               varchar(150),
    phone               varchar(20),
    address_line        varchar(255),
    representative_name varchar(150),
    contact_name        varchar(150),
    status              customer_status  NOT NULL DEFAULT 'PENDING',
    contract_id         bigint,
    bank_account_id     bigint,
    created_at          timestamptz      NOT NULL DEFAULT now(),
    updated_at          timestamptz      NOT NULL DEFAULT now(),
    CONSTRAINT uq_customer_code UNIQUE (code)
);
CREATE UNIQUE INDEX uq_customer_tax_code ON customer (tax_code) WHERE tax_code IS NOT NULL;

ALTER TABLE user_account
    ADD CONSTRAINT fk_user_account_customer
    FOREIGN KEY (customer_id) REFERENCES customer (id);

CREATE TABLE contract (
    id                      bigint           PRIMARY KEY,
    customer_id             bigint           NOT NULL REFERENCES customer (id),
    contract_no             varchar(30)      NOT NULL,
    start_date              date             NOT NULL,
    end_date                date,
    status                  contract_status  NOT NULL DEFAULT 'DRAFT',
    signed_at               timestamptz,
    note                    varchar(500),
    created_by              bigint           NOT NULL REFERENCES user_account (id),
    reviewed_by             bigint           REFERENCES user_account (id),
    approved_by             bigint           REFERENCES user_account (id),
    discount_pct            numeric(5,2)     NOT NULL DEFAULT 0,
    contact_email           varchar(150)     NOT NULL,
    payment_term_days       smallint         NOT NULL DEFAULT 30,
    billing_cycle           billing_cycle    NOT NULL DEFAULT 'MONTHLY',
    recon_cycle             billing_cycle    NOT NULL DEFAULT 'MONTHLY',
    credit_limit            numeric(18,2)    NOT NULL DEFAULT 0,
    cod_limit_per_order     numeric(18,2),
    complaint_deadline_days smallint         NOT NULL DEFAULT 7,
    created_at              timestamptz      NOT NULL DEFAULT now(),
    updated_at              timestamptz      NOT NULL DEFAULT now(),
    CONSTRAINT uq_contract_no    UNIQUE (contract_no),
    CONSTRAINT ck_contract_dates CHECK (end_date IS NULL OR end_date >= start_date)
);
CREATE INDEX ix_contract_customer    ON contract (customer_id);
CREATE INDEX ix_contract_created_by  ON contract (created_by);
CREATE INDEX ix_contract_reviewed_by ON contract (reviewed_by);
CREATE INDEX ix_contract_approved_by ON contract (approved_by);

CREATE TABLE contract_appendix (
    id              bigint           PRIMARY KEY,
    contract_id     bigint           NOT NULL REFERENCES contract (id),
    appendix_no     varchar(30)      NOT NULL,
    effective_from  date             NOT NULL,
    effective_to    date,
    content         text,
    status          appendix_status  NOT NULL DEFAULT 'DRAFT',
    created_at      timestamptz      NOT NULL DEFAULT now(),
    updated_at      timestamptz      NOT NULL DEFAULT now(),
    CONSTRAINT uq_contract_appendix_no    UNIQUE (contract_id, appendix_no),
    CONSTRAINT ck_contract_appendix_dates CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE INDEX ix_contract_appendix_contract ON contract_appendix (contract_id);

CREATE TABLE bank_account (
    id              bigint        PRIMARY KEY,
    customer_id     bigint        NOT NULL REFERENCES customer (id),
    bank_name       varchar(100)  NOT NULL,
    account_number  varchar(30)   NOT NULL,
    account_holder  varchar(150)  NOT NULL,
    effective_from  date          NOT NULL DEFAULT current_date,
    is_default      boolean       NOT NULL DEFAULT false,
    is_active       boolean       NOT NULL DEFAULT true,
    created_at      timestamptz   NOT NULL DEFAULT now(),
    updated_at      timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_bank_account UNIQUE (customer_id, bank_name, account_number)
);
CREATE UNIQUE INDEX uq_bank_account_default ON bank_account (customer_id) WHERE is_default;

ALTER TABLE customer
    ADD CONSTRAINT fk_customer_contract     FOREIGN KEY (contract_id)     REFERENCES contract (id),
    ADD CONSTRAINT fk_customer_bank_account FOREIGN KEY (bank_account_id) REFERENCES bank_account (id);
CREATE INDEX ix_customer_contract     ON customer (contract_id);
CREATE INDEX ix_customer_bank_account ON customer (bank_account_id);

CREATE TABLE pickup_address (
    id                 bigint        PRIMARY KEY,
    customer_id        bigint        NOT NULL REFERENCES customer (id),
    ward_id            bigint        NOT NULL REFERENCES ward_catalog (id),
    contact_name       varchar(150)  NOT NULL,
    contact_phone      varchar(20)   NOT NULL,
    address_line       varchar(255)  NOT NULL,
    is_default         boolean       NOT NULL DEFAULT false,
    is_active          boolean       NOT NULL DEFAULT true,
    created_at         timestamptz   NOT NULL DEFAULT now(),
    updated_at         timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX ix_pickup_address_customer ON pickup_address (customer_id);
CREATE INDEX ix_pickup_address_ward     ON pickup_address (ward_id);
CREATE UNIQUE INDEX uq_pickup_address_default ON pickup_address (customer_id) WHERE is_default;

CREATE TABLE change_request (
    id            bigint                 PRIMARY KEY,
    customer_id   bigint                 NOT NULL REFERENCES customer (id),
    entity_type   varchar(50)            NOT NULL,
    entity_id     bigint,
    old_value     jsonb,
    new_value     jsonb                  NOT NULL,
    reason        varchar(500),
    status        change_request_status  NOT NULL DEFAULT 'PENDING',
    requested_by  bigint                 NOT NULL REFERENCES user_account (id),
    reviewed_by   bigint                 REFERENCES user_account (id),
    reviewed_at   timestamptz,
    review_note   varchar(500),
    created_at    timestamptz            NOT NULL DEFAULT now(),
    updated_at    timestamptz            NOT NULL DEFAULT now(),
    CONSTRAINT ck_change_request_reviewed
        CHECK (status IN ('PENDING', 'CANCELLED') OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL))
);
CREATE INDEX ix_change_request_customer ON change_request (customer_id);
CREATE INDEX ix_change_request_status   ON change_request (status);
CREATE INDEX ix_change_request_entity   ON change_request (entity_type, entity_id);
CREATE UNIQUE INDEX uq_change_request_pending ON change_request (customer_id, entity_type)
    WHERE status = 'PENDING';

CREATE TABLE business_document (
    id            bigint        PRIMARY KEY,
    customer_id   bigint        NOT NULL REFERENCES customer (id),
    doc_type      varchar(30)   NOT NULL,
    file_url      varchar(500)  NOT NULL,
    verify_status verify_status NOT NULL,
    verified_by   bigint        REFERENCES user_account (id),
    verified_at   timestamptz
);
CREATE INDEX ix_business_document_customer ON business_document (customer_id);
CREATE INDEX ix_business_document_status   ON business_document (verify_status);
