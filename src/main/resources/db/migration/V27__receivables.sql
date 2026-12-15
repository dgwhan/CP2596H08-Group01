-- Customer payments and invoices.

CREATE TYPE invoice_source AS ENUM ('ORDER', 'RECONCILIATION', 'MANUAL');
CREATE TYPE invoice_status AS ENUM ('DRAFT', 'ISSUED', 'PARTIALLY_PAID', 'PAID', 'OVERDUE', 'VOID');
CREATE TYPE adjustment_direction AS ENUM ('INCREASE', 'DECREASE');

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
CREATE INDEX ix_payment_customer ON payment (customer_id, paid_at);
CREATE INDEX ix_payment_recorded_by ON payment (recorded_by);

CREATE TABLE invoice (
    id                   bigint          PRIMARY KEY,
    customer_id          bigint          NOT NULL REFERENCES customer (id),
    contract_id          bigint          NOT NULL REFERENCES contract (id),
    statement_id         bigint          REFERENCES reconciliation_statement (id),
    issued_by            bigint          NOT NULL REFERENCES user_account (id),
    invoice_no           varchar(30)     NOT NULL,
    source_type          invoice_source  NOT NULL,
    period_from          date            NOT NULL,
    period_to            date            NOT NULL,
    issue_date           date            NOT NULL,
    due_date             date            NOT NULL,
    subtotal             numeric(18,2)   NOT NULL,
    discount_total       numeric(18,2)   NOT NULL,
    compensation_deduct  numeric(18,2)   NOT NULL,
    total_amount         numeric(18,2)   NOT NULL,
    paid_amount          numeric(18,2)   NOT NULL,
    status               invoice_status  NOT NULL,
    CONSTRAINT uq_invoice_no UNIQUE (invoice_no)
);
CREATE INDEX ix_invoice_customer ON invoice (customer_id, issue_date);
CREATE INDEX ix_invoice_contract ON invoice (contract_id);
CREATE INDEX ix_invoice_statement ON invoice (statement_id);
CREATE INDEX ix_invoice_status ON invoice (status);

CREATE TABLE invoice_line (
    id                bigint         PRIMARY KEY,
    invoice_id        bigint         NOT NULL REFERENCES invoice (id),
    order_id          bigint         NOT NULL REFERENCES shipment_order (id),
    fee_amount        numeric(18,2)  NOT NULL,
    surcharge_amount numeric(18,2)  NOT NULL,
    discount_amount  numeric(18,2)  NOT NULL,
    line_total        numeric(18,2)  NOT NULL
);
CREATE INDEX ix_invoice_line_invoice ON invoice_line (invoice_id);
CREATE INDEX ix_invoice_line_order ON invoice_line (order_id);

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
CREATE INDEX ix_adjustment_note_status ON adjustment_note (status);
