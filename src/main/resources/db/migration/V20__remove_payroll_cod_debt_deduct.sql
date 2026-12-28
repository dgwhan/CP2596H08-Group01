DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payroll_line
        WHERE cod_debt_deduct <> 0
    ) THEN
        RAISE EXCEPTION 'Cannot drop payroll_line.cod_debt_deduct: non-zero payroll deductions exist';
    END IF;

    ALTER TABLE payroll_line DROP COLUMN cod_debt_deduct;
END;
$$;
