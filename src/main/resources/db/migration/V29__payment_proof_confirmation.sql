ALTER TABLE payment_proof
    ADD COLUMN version bigint NOT NULL DEFAULT 0,
    ADD COLUMN reviewed_at timestamptz,
    ADD COLUMN payment_id bigint REFERENCES payment (id),
    ADD COLUMN bank_reference varchar(50);

CREATE UNIQUE INDEX uq_payment_proof_bank_reference ON payment_proof (bank_reference)
    WHERE bank_reference IS NOT NULL;
