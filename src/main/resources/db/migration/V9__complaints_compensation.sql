-- =====================================================================
-- V9__complaints_compensation.sql
-- Module: Customer complaints, evidence, history & compensation (SND-4, ADM-4)
-- =====================================================================

CREATE TYPE complaint_type      AS ENUM ('LOST', 'DAMAGED', 'DELAYED', 'MISSING_ITEM', 'OTHER');
CREATE TYPE complaint_status    AS ENUM ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'REJECTED', 'CLOSED');
CREATE TYPE complaint_action    AS ENUM ('CREATED', 'ASSIGNED', 'COMMENTED', 'RESOLVED', 'CLOSED');
CREATE TYPE compensation_method AS ENUM ('REFUND', 'DISCOUNT', 'REPLACEMENT', 'OTHER');
CREATE TYPE compensation_status AS ENUM ('PENDING', 'APPROVED', 'REJECTED', 'ISSUED');

CREATE TABLE complaint (
    id             bigint           PRIMARY KEY,
    order_id       bigint           NOT NULL REFERENCES shipment_order (id),
    incident_id    bigint           REFERENCES incident (id),
    assignee_id    bigint           REFERENCES user_account (id),
    created_by     bigint           NOT NULL REFERENCES user_account (id),
    complaint_no   varchar(20)      NOT NULL,
    complaint_type complaint_type   NOT NULL,
    description    varchar(1000)    NOT NULL,
    claim_amount   numeric(18,2)    NOT NULL,
    status         complaint_status NOT NULL,
    due_at         timestamptz,
    CONSTRAINT uq_complaint_no UNIQUE (complaint_no)
);
CREATE INDEX ix_complaint_order    ON complaint (order_id);
CREATE INDEX ix_complaint_incident ON complaint (incident_id);
CREATE INDEX ix_complaint_assignee ON complaint (assignee_id);
CREATE INDEX ix_complaint_status   ON complaint (status);

CREATE TABLE complaint_history (
    id               bigint           PRIMARY KEY,
    complaint_id     bigint           NOT NULL REFERENCES complaint (id),
    actor_id         bigint           NOT NULL REFERENCES user_account (id),
    complaint_action complaint_action NOT NULL,
    note             varchar(255)     NOT NULL,
    created_at       timestamptz      NOT NULL
);
CREATE INDEX ix_complaint_history_complaint ON complaint_history (complaint_id, created_at);

CREATE TABLE complaint_evidence (
    id           bigint        PRIMARY KEY,
    complaint_id bigint        NOT NULL REFERENCES complaint (id),
    file_url     varchar(500)  NOT NULL,
    file_type    varchar(20)   NOT NULL
);
CREATE INDEX ix_complaint_evidence_complaint ON complaint_evidence (complaint_id);

CREATE TABLE compensation (
    id           bigint               PRIMARY KEY,
    complaint_id bigint               NOT NULL REFERENCES complaint (id),
    invoice_id   bigint               REFERENCES invoice (id),
    statement_id bigint               REFERENCES reconciliation_statement (id),
    approved_by  bigint               REFERENCES user_account (id),
    method       compensation_method  NOT NULL,
    amount       numeric(18,2)        NOT NULL,
    status       compensation_status  NOT NULL
);
CREATE INDEX ix_compensation_complaint ON compensation (complaint_id);
CREATE INDEX ix_compensation_invoice   ON compensation (invoice_id);
CREATE INDEX ix_compensation_statement ON compensation (statement_id);

