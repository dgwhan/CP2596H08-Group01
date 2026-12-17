-- In payroll, the delivery role is called Shipper.
-- Rename the enum value so policies and staff profiles use the business term.
ALTER TYPE staff_type RENAME VALUE 'COURIER' TO 'SHIPPER';
