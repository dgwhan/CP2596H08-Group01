-- Add the agreed payroll period, employment start, and policy attribution fields.
ALTER TABLE payroll_period
    ADD COLUMN pay_date date,
    ADD COLUMN staff_type staff_type;

-- Existing payroll runs receive the scheduled tenth of the following month.
UPDATE payroll_period
SET pay_date = (date_trunc('month', to_date)::date + INTERVAL '1 month 9 days')::date;

-- Backfill the group only when the existing roster belongs to one staff type.
UPDATE payroll_period period
SET staff_type = roster.staff_type
FROM (
    SELECT line.period_id, MIN(profile.staff_type::text)::staff_type AS staff_type
    FROM payroll_line line
    JOIN staff_profile profile ON profile.id = line.staff_id
    GROUP BY line.period_id
    HAVING COUNT(DISTINCT profile.staff_type) = 1
) roster
WHERE roster.period_id = period.id;

ALTER TABLE staff_profile
    ADD COLUMN employment_start_date date;

ALTER TABLE payroll_line_item
    ADD COLUMN pay_policy_id bigint REFERENCES pay_policy (id);

-- Existing items inherit the policy already recorded on their payroll line.
UPDATE payroll_line_item item
SET pay_policy_id = line.pay_policy_id
FROM payroll_line line
WHERE line.id = item.payroll_line_id;
