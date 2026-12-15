-- Field operations, scans, trips and delivery attempts.

-- The supplied diagrams specify only trip.id. Add other trip attributes later
-- through an additive migration when their design is available.
CREATE TABLE trip (
    id bigint PRIMARY KEY
);

CREATE TYPE scan_type AS ENUM ('PICKUP', 'HUB_IN', 'HUB_OUT', 'DELIVERY');
CREATE TYPE scan_result AS ENUM ('SUCCESS', 'FAILED');
CREATE TYPE trip_stop_status AS ENUM ('PENDING', 'ARRIVED', 'COMPLETED', 'SKIPPED');
CREATE TYPE incident_severity AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL');
CREATE TYPE incident_status AS ENUM ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED');
CREATE TYPE fault_kind AS ENUM ('STAFF', 'CUSTOMER', 'VEHICLE', 'OPERATIONAL', 'EXTERNAL', 'OTHER');
CREATE TYPE attempt_result AS ENUM ('SUCCESS', 'FAILED');
CREATE TYPE fail_reason AS ENUM ('CUSTOMER_UNAVAILABLE', 'WRONG_ADDRESS', 'CUSTOMER_REFUSED', 'DAMAGED', 'OTHER');

CREATE TABLE trip_shipment (
    id          bigint           PRIMARY KEY,
    trip_id     bigint           NOT NULL REFERENCES trip (id),
    order_id    bigint           NOT NULL REFERENCES shipment_order (id),
    stop_seq    smallint         NOT NULL,
    stop_status trip_stop_status NOT NULL
);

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
    id               bigint         PRIMARY KEY,
    order_id         bigint         NOT NULL REFERENCES shipment_order (id),
    trip_shipment_id bigint         NOT NULL REFERENCES trip_shipment (id),
    staff_id         bigint         NOT NULL REFERENCES staff_profile (id),
    attempt_no       smallint       NOT NULL,
    result           attempt_result NOT NULL,
    fail_reason      fail_reason,
    note             varchar(255),
    attempted_at     timestamptz    NOT NULL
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
