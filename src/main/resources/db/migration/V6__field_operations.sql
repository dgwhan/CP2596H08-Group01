-- =====================================================================
-- V6__field_operations.sql
-- Module: Trips, scans, delivery attempts, proof of delivery & incidents (DSP-3, DSP-4, EXE)
-- =====================================================================

CREATE TYPE trip_type        AS ENUM ('PICKUP', 'LINEHAUL', 'DELIVERY');
CREATE TYPE trip_status      AS ENUM ('DRAFT', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED');
CREATE TYPE scan_type        AS ENUM ('PICKUP', 'HUB_IN', 'HUB_OUT', 'DELIVERY');
CREATE TYPE scan_result      AS ENUM ('SUCCESS', 'FAILED');
CREATE TYPE trip_stop_status AS ENUM ('PENDING', 'ARRIVED', 'COMPLETED', 'SKIPPED');
CREATE TYPE incident_severity AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL');
CREATE TYPE incident_status  AS ENUM ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED');
CREATE TYPE fault_kind       AS ENUM ('STAFF', 'CUSTOMER', 'VEHICLE', 'OPERATIONAL', 'EXTERNAL', 'OTHER');
CREATE TYPE attempt_result   AS ENUM ('SUCCESS', 'FAILED');
CREATE TYPE fail_reason      AS ENUM ('CUSTOMER_UNAVAILABLE', 'WRONG_ADDRESS', 'CUSTOMER_REFUSED', 'DAMAGED', 'OTHER');

CREATE TABLE trip (
    id                 bigint       PRIMARY KEY,
    hub_id             bigint       REFERENCES hub (id),
    vehicle_id         bigint       REFERENCES vehicle (id),
    primary_staff_id   bigint       REFERENCES staff_profile (id),
    assistant_staff_id bigint       REFERENCES staff_profile (id),
    trip_code          varchar(30),
    trip_type          trip_type    NOT NULL DEFAULT 'DELIVERY',
    trip_date          date,
    shift_code         varchar(10),
    status             trip_status  NOT NULL DEFAULT 'DRAFT',
    note               varchar(255),
    created_at         timestamptz  NOT NULL DEFAULT now(),
    updated_at         timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uq_trip_code UNIQUE (trip_code)
);
CREATE INDEX ix_trip_hub_date ON trip (hub_id, trip_date);
CREATE INDEX ix_trip_staff    ON trip (primary_staff_id);
CREATE INDEX ix_trip_vehicle  ON trip (vehicle_id);

CREATE TABLE trip_shipment (
    id          bigint           PRIMARY KEY,
    trip_id     bigint           NOT NULL REFERENCES trip (id),
    order_id    bigint           NOT NULL REFERENCES shipment_order (id),
    stop_seq    smallint         NOT NULL,
    stop_status trip_stop_status NOT NULL
);
CREATE INDEX ix_trip_shipment_trip  ON trip_shipment (trip_id);
CREATE INDEX ix_trip_shipment_order ON trip_shipment (order_id);

CREATE TABLE scan_event (
    id          bigint       PRIMARY KEY,
    order_id    bigint       NOT NULL REFERENCES shipment_order (id),
    hub_id      bigint       NOT NULL REFERENCES hub (id),
    trip_id     bigint       REFERENCES trip (id),
    scanned_by  bigint       NOT NULL REFERENCES staff_profile (id),
    scan_type   scan_type    NOT NULL,
    scan_result scan_result  NOT NULL,
    scanned_at  timestamptz  NOT NULL
);
CREATE INDEX ix_scan_event_order ON scan_event (order_id, scanned_at);

CREATE TABLE incident (
    id            bigint             PRIMARY KEY,
    order_id      bigint             REFERENCES shipment_order (id),
    trip_id       bigint             REFERENCES trip (id),
    assignee_id   bigint             REFERENCES staff_profile (id),
    incident_no   varchar(20)        NOT NULL,
    incident_type varchar(30)        NOT NULL,
    severity      incident_severity  NOT NULL,
    status        incident_status    NOT NULL,
    description   varchar(500)       NOT NULL,
    due_at        timestamptz,
    root_cause    varchar(255),
    fault_kind    fault_kind,
    closed_at     timestamptz,
    CONSTRAINT uq_incident_no UNIQUE (incident_no)
);

CREATE TABLE delivery_attempt (
    id                 bigint         PRIMARY KEY,
    order_id           bigint         NOT NULL REFERENCES shipment_order (id),
    trip_shipment_id   bigint         NOT NULL REFERENCES trip_shipment (id),
    staff_id           bigint         NOT NULL REFERENCES staff_profile (id),
    attempt_no         smallint       NOT NULL,
    result             attempt_result NOT NULL,
    fail_reason        fail_reason,
    is_objective_fault boolean        NOT NULL DEFAULT false,
    note               varchar(255),
    attempted_at       timestamptz    NOT NULL
);

CREATE TABLE delivery_proof (
    id          bigint        PRIMARY KEY,
    attempt_id  bigint        NOT NULL REFERENCES delivery_attempt (id),
    proof_type  varchar(10)   NOT NULL,
    file_url    varchar(500),
    otp_hash    varchar(100),
    lat         numeric(9,6),
    lng         numeric(9,6),
    taken_at    timestamptz   NOT NULL
);

CREATE TABLE incident_action (
    id            bigint        PRIMARY KEY,
    incident_id   bigint        NOT NULL REFERENCES incident (id),
    performed_by  bigint        NOT NULL REFERENCES staff_profile (id),
    action_type   varchar(30)   NOT NULL,
    note          varchar(255),
    performed_at  timestamptz   NOT NULL
);

