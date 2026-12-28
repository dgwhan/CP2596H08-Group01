-- ACC-4 schema scaffold: COD debt payments and reconciliation fields.
ALTER TYPE cod_status ADD VALUE IF NOT EXISTS 'RECONCILED';
ALTER TYPE debt_status ADD VALUE IF NOT EXISTS 'PENDING_CONFIRM';
ALTER TYPE debt_status ADD VALUE IF NOT EXISTS 'CONFIRMED';
ALTER TYPE statement_line_type ADD VALUE IF NOT EXISTS 'DELIVERY_FEE';
ALTER TYPE statement_line_type ADD VALUE IF NOT EXISTS 'RETURN_FEE';
ALTER TYPE statement_line_type ADD VALUE IF NOT EXISTS 'CARRY_OVER';
ALTER TYPE fee_settlement ADD VALUE IF NOT EXISTS 'COD_SETTLED';

ALTER TABLE staff_cod_debt
    ADD COLUMN decision_no varchar(50),
    ADD COLUMN decision_date date;

CREATE TABLE staff_cod_debt_payment (
    id          bigint         PRIMARY KEY DEFAULT nextval('app_id_seq'),
    debt_id     bigint         NOT NULL REFERENCES staff_cod_debt (id),
    amount      numeric(18,2)  NOT NULL,
    paid_at     timestamptz   NOT NULL,
    received_by bigint         NOT NULL REFERENCES user_account (id),
    note        varchar(255)
);
CREATE INDEX ix_staff_cod_debt_payment_debt ON staff_cod_debt_payment (debt_id);

ALTER TABLE statement_line ALTER COLUMN order_id DROP NOT NULL;
ALTER TABLE statement_line ADD COLUMN note varchar(255);

ALTER TABLE shipment_order RENAME COLUMN hold_from_recon TO held_from_recon;
ALTER TABLE shipment_order ADD COLUMN hold_reason varchar(255);
