-- ACC-2 payroll schema additions.
-- Business rules (policy overlap, period transitions, immutability and audit)
-- are enforced by the application service layer.

-- Staff classification used to select compensation policies.
ALTER TABLE staff_profile
    ADD COLUMN staff_type staff_type NOT NULL DEFAULT 'OTHER';

UPDATE staff_profile sp
   SET staff_type = CASE r.code
       WHEN 'DRIVER' THEN 'DRIVER'::staff_type
       WHEN 'DELIVERYPERSON' THEN 'COURIER'::staff_type
       ELSE 'OTHER'::staff_type
   END
  FROM user_account ua
  JOIN role r ON r.id = ua.role_id
 WHERE sp.user_id = ua.id;

CREATE INDEX ix_staff_profile_staff_type
    ON staff_profile (staff_type);

-- ACC-2 statuses and line item types.
ALTER TYPE payroll_status
    ADD VALUE IF NOT EXISTS 'CANCELLED';

ALTER TYPE item_type
    ADD VALUE IF NOT EXISTS 'PENALTY_FAIL';
ALTER TYPE item_type
    ADD VALUE IF NOT EXISTS 'PENALTY_LATE';
ALTER TYPE item_type
    ADD VALUE IF NOT EXISTS 'PENALTY_VIOLATION';
ALTER TYPE item_type
    ADD VALUE IF NOT EXISTS 'WAIVED';

-- Payment details are recorded per staff line, since a period can be paid in parts.
ALTER TABLE payroll_line
    ADD COLUMN payment_method varchar(20);

ALTER TABLE payroll_adjustment
    ADD COLUMN source_period_id bigint REFERENCES payroll_period (id);

ALTER TABLE delivery_attempt
    ADD COLUMN is_objective_fault boolean NOT NULL DEFAULT false;

-- Default COD debt deduction cap: 50 percent of eligible payroll.
INSERT INTO system_setting (id, key, value, description)
SELECT COALESCE(MAX(id), 0) + 1,
       'payroll.cod_deduct_max_pct',
       '50',
       'Maximum percentage of payroll that can be deducted for COD debt per period'
  FROM system_setting
HAVING NOT EXISTS (
       SELECT 1
         FROM system_setting
        WHERE key = 'payroll.cod_deduct_max_pct'
  );

-- Structural constraints only. Payroll business rules are validated in services.
ALTER TABLE pay_policy
    ADD CONSTRAINT ck_pay_policy_dates
        CHECK (effective_to IS NULL OR effective_to >= effective_from),
    ADD CONSTRAINT ck_pay_policy_amounts
        CHECK (per_order_amount >= 0 AND per_trip_amount >= 0);

ALTER TABLE payroll_period
    ADD CONSTRAINT ck_payroll_period_dates
        CHECK (to_date >= from_date);

ALTER TABLE payroll_line
    ADD CONSTRAINT uq_payroll_line_period_staff
        UNIQUE (period_id, staff_id),
    ADD CONSTRAINT ck_payroll_line_amounts
        CHECK (
            order_amount >= 0
            AND trip_amount >= 0
            AND bonus_amount >= 0
            AND allowance_amount >= 0
            AND penalty_amount >= 0
            AND cod_debt_deduct >= 0
        ),
    ADD CONSTRAINT ck_payroll_line_payment_method
        CHECK (payment_method IS NULL OR payment_method IN ('CASH', 'BANK_TRANSFER')),
    ADD CONSTRAINT ck_payroll_line_paid_fields
        CHECK (
            paid_at IS NULL
            OR (
                payment_method IS NOT NULL
                AND payment_ref IS NOT NULL
                AND length(btrim(payment_ref)) > 0
            )
        );

ALTER TABLE payroll_adjustment
    ADD CONSTRAINT ck_payroll_adjustment_reason
        CHECK (length(btrim(reason)) > 0),
    ADD CONSTRAINT ck_payroll_adjustment_amount
        CHECK (amount <> 0);

ALTER TABLE system_setting
    ADD CONSTRAINT ck_payroll_cod_deduct_max_pct
        CHECK (
            key <> 'payroll.cod_deduct_max_pct'
            OR value ~ '^(100|[0-9]{1,2})$'
        );

CREATE INDEX ix_payroll_adjustment_source
    ON payroll_adjustment (source_period_id);
