CREATE TYPE staff_type   AS ENUM ('DRIVER','SHIPPER');
CREATE TYPE staff_status AS ENUM ('ACTIVE','ON_LEAVE','INACTIVE');

ALTER TABLE staff_profile
    ADD COLUMN employee_code  varchar(30),
    ADD COLUMN full_name      varchar(150),
    ADD COLUMN phone          varchar(20),
    ADD COLUMN staff_type     staff_type,
    ADD COLUMN status         staff_status,
    ADD COLUMN status_note    varchar(255),
    ADD COLUMN license_no     varchar(30),
    ADD COLUMN license_class  varchar(10),
    ADD COLUMN license_expiry date,
    ADD CONSTRAINT uq_staff_employee_code UNIQUE (employee_code),
    ADD CONSTRAINT uq_staff_license_no    UNIQUE (license_no);