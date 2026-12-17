-- Keep period creation and calculation metadata for Accountant review.
ALTER TABLE payroll_period
    ADD COLUMN created_by bigint REFERENCES user_account (id),
    ADD COLUMN created_at timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN calculated_at timestamptz;
