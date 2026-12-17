ALTER TABLE staff_profile
    ADD COLUMN IF NOT EXISTS daily_capacity smallint,
    ADD COLUMN IF NOT EXISTS vehicle_type   varchar(50);

CREATE TABLE IF NOT EXISTS staff_ward_assignment (
    staff_id bigint NOT NULL REFERENCES staff_profile (id),
    ward_id  bigint NOT NULL REFERENCES ward_catalog (id),
    PRIMARY KEY (staff_id, ward_id)
);