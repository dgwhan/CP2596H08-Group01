CREATE TYPE vehicle_status AS ENUM ('AVAILABLE','IN_USE','MAINTENANCE','RETIRED');

CREATE TABLE vehicle (
    id                     bigint         PRIMARY KEY,
    hub_id                 bigint         REFERENCES hub (id),
    plate_no               varchar(15)    NOT NULL,
    vehicle_type           varchar(50)    NOT NULL,
    payload_kg             numeric(10,2)  NOT NULL,
    volume_m3              numeric(8,2)   NOT NULL,
    status                 vehicle_status NOT NULL DEFAULT 'AVAILABLE',
    inspection_expiry      date,
    insurance_expiry       date,
    -- cột bổ sung ngoài Form 06
    required_license_class varchar(10)    NOT NULL,
    status_note            varchar(255),
    created_at             timestamptz    NOT NULL DEFAULT now(),
    updated_at             timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT uq_vehicle_plate   UNIQUE (plate_no),
    CONSTRAINT ck_vehicle_payload CHECK (payload_kg > 0),
    CONSTRAINT ck_vehicle_volume  CHECK (volume_m3 > 0)
);
CREATE INDEX ix_vehicle_hub ON vehicle (hub_id);