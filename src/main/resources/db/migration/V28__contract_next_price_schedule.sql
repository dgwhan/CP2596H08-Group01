ALTER TABLE contract
    ADD COLUMN next_price_table_id bigint REFERENCES price_table (id),
    ADD COLUMN next_start_date date,
    ADD COLUMN next_discount_pct numeric(5,2),
    ADD COLUMN next_confirmed_by bigint REFERENCES user_account (id),
    ADD COLUMN next_confirmed_at timestamptz,
    ADD COLUMN next_document_ref varchar(100);

ALTER TABLE contract
    ADD CONSTRAINT ck_contract_next_price_pair
        CHECK ((next_price_table_id IS NULL) = (next_start_date IS NULL)),
    ADD CONSTRAINT ck_contract_next_confirmation_pair
        CHECK ((next_confirmed_by IS NULL) = (next_confirmed_at IS NULL)),
    ADD CONSTRAINT ck_contract_next_price_dates
        CHECK (next_start_date IS NULL OR
               (next_start_date >= start_date AND (end_date IS NULL OR next_start_date <= end_date))),
    ADD CONSTRAINT ck_contract_next_discount
        CHECK (next_discount_pct IS NULL OR (next_discount_pct >= 0 AND next_discount_pct <= 100)),
    ADD CONSTRAINT ck_contract_confirmed_next_price_complete
        CHECK (next_confirmed_at IS NULL OR
               (next_price_table_id IS NOT NULL AND next_start_date IS NOT NULL AND next_discount_pct IS NOT NULL));

ALTER TABLE contract
    ADD CONSTRAINT ck_contract_discount_pct_range
        CHECK (discount_pct >= 0 AND discount_pct <= 100);

CREATE INDEX ix_contract_next_price_table ON contract (next_price_table_id);

ALTER TABLE shipment_order
    ADD COLUMN contract_discount_pct numeric(5,2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_order_contract_discount_pct
        CHECK (contract_discount_pct >= 0 AND contract_discount_pct <= 100);
