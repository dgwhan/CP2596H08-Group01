-- =====================================================================
-- V8__finance_cod_receivables.sql
-- Module: COD remittances, reconciliation statements & AR invoices/payments (ACC-3, ACC-4)
-- =====================================================================

CREATE TYPE cod_status           AS ENUM ('PENDING', 'COLLECTED', 'REMITTED', 'DISPUTED');
CREATE TYPE statement_status     AS ENUM ('DRAFT', 'SENT', 'CLOSED', 'PAID');
CREATE TYPE statement_line_type  AS ENUM ('COD', 'SHIPPING_FEE', 'SURCHARGE', 'DISCOUNT', 'COMPENSATION', 'ADJUSTMENT');
CREATE TYPE debt_status          AS ENUM ('OPEN', 'PARTIAL', 'SETTLED');
CREATE TYPE invoice_source       AS ENUM ('ORDER', 'RECONCILIATION', 'MANUAL');
CREATE TYPE invoice_status       AS ENUM ('DRAFT', 'ISSUED', 'PARTIALLY_PAID', 'PAID', 'OVERDUE', 'VOID');
CREATE TYPE adjustment_direction AS ENUM ('INCREASE', 'DECREASE');

CREATE TABLE cod_remittance (
    id             bigint         PRIMARY KEY,
    staff_id       bigint         NOT NULL REFERENCES staff_profile (id),
    received_by    bigint         NOT NULL REFERENCES user_account (id),
    remittance_no  varchar(30)    NOT NULL,
    business_date  date           NOT NULL,
    expected_total numeric(18,2)  NOT NULL,
    received_total numeric(18,2)  NOT NULL,
    diff_amount    numeric(18,2)  NOT NULL,
    received_at    timestamptz    NOT NULL,
    CONSTRAINT uq_cod_remittance_no UNIQUE (remittance_no)
);

CREATE TABLE reconciliation_statement (
    id              bigint            PRIMARY KEY,
    customer_id     bigint            NOT NULL REFERENCES customer (id),
    contract_id     bigint            NOT NULL REFERENCES contract (id),
    bank_account_id bigint            REFERENCES bank_account (id),
    period_from     date              NOT NULL,
    period_to       date              NOT NULL,
    total_cod       numeric(18,2)     NOT NULL,
    total_fee       numeric(18,2)     NOT NULL,
    net_payable     numeric(18,2)     NOT NULL,
    status          statement_status  NOT NULL,
    sent_at         timestamptz,
    closed_at       timestamptz,
    paid_at         timestamptz,
    transfer_ref    varchar(50)
);
CREATE INDEX ix_reconciliation_statement_customer ON reconciliation_statement (customer_id, period_from, period_to);
CREATE INDEX ix_reconciliation_statement_contract ON reconciliation_statement (contract_id);

CREATE TABLE cod_collection (
    id               bigint         PRIMARY KEY,
    order_id         bigint         NOT NULL REFERENCES shipment_order (id),
    staff_id         bigint         NOT NULL REFERENCES staff_profile (id),
    remittance_id    bigint         REFERENCES cod_remittance (id),
    expected_amount  numeric(18,2)  NOT NULL,
    collected_amount numeric(18,2)  NOT NULL,
    diff_amount      numeric(18,2)  NOT NULL,
    status           cod_status     NOT NULL,
    collected_at     timestamptz    NOT NULL,
    CONSTRAINT uq_cod_collection_order UNIQUE (order_id)
);
CREATE INDEX ix_cod_collection_staff      ON cod_collection (staff_id);
CREATE INDEX ix_cod_collection_remittance ON cod_collection (remittance_id);

CREATE TABLE statement_line (
    id                bigint              PRIMARY KEY,
    statement_id      bigint              NOT NULL REFERENCES reconciliation_statement (id),
    order_id          bigint              NOT NULL REFERENCES shipment_order (id),
    cod_collection_id bigint              REFERENCES cod_collection (id),
    line_type         statement_line_type NOT NULL,
    amount            numeric(18,2)       NOT NULL
);
CREATE INDEX ix_statement_line_statement      ON statement_line (statement_id);
CREATE INDEX ix_statement_line_order          ON statement_line (order_id);
CREATE INDEX ix_statement_line_cod_collection ON statement_line (cod_collection_id);

CREATE TABLE staff_cod_debt (
    id            bigint        PRIMARY KEY,
    staff_id      bigint        NOT NULL REFERENCES staff_profile (id),
    remittance_id bigint        REFERENCES cod_remittance (id),
    amount        numeric(18,2) NOT NULL,
    remaining     numeric(18,2) NOT NULL,
    status        debt_status   NOT NULL,
    created_at    timestamptz   NOT NULL
);
CREATE INDEX ix_staff_cod_debt_staff      ON staff_cod_debt (staff_id);
CREATE INDEX ix_staff_cod_debt_remittance ON staff_cod_debt (remittance_id);

CREATE TABLE payment (
    id           bigint         PRIMARY KEY,
    customer_id  bigint         NOT NULL REFERENCES customer (id),
    recorded_by  bigint         NOT NULL REFERENCES user_account (id),
    amount       numeric(18,2)  NOT NULL,
    paid_at      timestamptz    NOT NULL,
    method       varchar(20)    NOT NULL,
    reference_no varchar(50),
    document_url varchar(500)
);
CREATE INDEX ix_payment_customer    ON payment (customer_id, paid_at);
CREATE INDEX ix_payment_recorded_by ON payment (recorded_by);

CREATE TABLE invoice (
    id                  bigint          PRIMARY KEY,
    customer_id         bigint          NOT NULL REFERENCES customer (id),
    contract_id         bigint          NOT NULL REFERENCES contract (id),
    statement_id        bigint          REFERENCES reconciliation_statement (id),
    issued_by           bigint          NOT NULL REFERENCES user_account (id),
    invoice_no          varchar(30)     NOT NULL,
    source_type         invoice_source  NOT NULL,
    period_from         date            NOT NULL,
    period_to           date            NOT NULL,
    issue_date          date            NOT NULL,
    due_date            date            NOT NULL,
    subtotal            numeric(18,2)   NOT NULL,
    discount_total      numeric(18,2)   NOT NULL,
    compensation_deduct numeric(18,2)   NOT NULL,
    total_amount        numeric(18,2)   NOT NULL,
    paid_amount         numeric(18,2)   NOT NULL,
    status              invoice_status  NOT NULL,
    CONSTRAINT uq_invoice_no UNIQUE (invoice_no)
);
CREATE INDEX ix_invoice_customer  ON invoice (customer_id, issue_date);
CREATE INDEX ix_invoice_contract  ON invoice (contract_id);
CREATE INDEX ix_invoice_statement ON invoice (statement_id);
CREATE INDEX ix_invoice_status    ON invoice (status);

CREATE TABLE invoice_line (
    id               bigint         PRIMARY KEY,
    invoice_id       bigint         NOT NULL REFERENCES invoice (id),
    order_id         bigint         NOT NULL REFERENCES shipment_order (id),
    fee_amount       numeric(18,2)  NOT NULL,
    surcharge_amount numeric(18,2)  NOT NULL,
    discount_amount  numeric(18,2)  NOT NULL,
    line_total       numeric(18,2)  NOT NULL
);
CREATE INDEX ix_invoice_line_invoice ON invoice_line (invoice_id);
CREATE INDEX ix_invoice_line_order   ON invoice_line (order_id);

CREATE TABLE payment_allocation (
    id         bigint         PRIMARY KEY,
    payment_id bigint         NOT NULL REFERENCES payment (id),
    invoice_id bigint         NOT NULL REFERENCES invoice (id),
    amount     numeric(18,2)  NOT NULL
);
CREATE INDEX ix_payment_allocation_payment ON payment_allocation (payment_id);
CREATE INDEX ix_payment_allocation_invoice ON payment_allocation (invoice_id);

CREATE TABLE adjustment_note (
    id           bigint                PRIMARY KEY,
    invoice_id   bigint                NOT NULL REFERENCES invoice (id),
    created_by   bigint                NOT NULL REFERENCES user_account (id),
    approved_by  bigint                REFERENCES user_account (id),
    direction    adjustment_direction  NOT NULL,
    amount       numeric(18,2)         NOT NULL,
    reason       varchar(255)          NOT NULL,
    document_url varchar(500),
    status       request_status        NOT NULL
);
CREATE INDEX ix_adjustment_note_invoice ON adjustment_note (invoice_id);
CREATE INDEX ix_adjustment_note_status  ON adjustment_note (status);

