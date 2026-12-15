-- Supporting tables for order status, fees, change requests and notifications.

CREATE TYPE fee_line_type AS ENUM ('BASE', 'SURCHARGE', 'DISCOUNT', 'OTHER');
CREATE TYPE change_type AS ENUM ('ADDRESS', 'RECIPIENT', 'PICKUP_DATE', 'CANCEL', 'OTHER');
CREATE TYPE notify_status AS ENUM ('PENDING', 'SENT', 'FAILED');
CREATE TYPE request_status AS ENUM ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED');

CREATE TABLE order_status_history (
    id           bigint        PRIMARY KEY,
    order_id     bigint        NOT NULL REFERENCES shipment_order (id),
    actor_id     bigint        REFERENCES user_account (id),
    from_status  order_status,
    to_status    order_status  NOT NULL,
    changed_at   timestamptz   NOT NULL,
    note         varchar(255)
);
CREATE INDEX ix_order_status_history_order ON order_status_history (order_id, changed_at);

CREATE TABLE order_fee_line (
    id            bigint         PRIMARY KEY,
    order_id      bigint         NOT NULL REFERENCES shipment_order (id),
    surcharge_id  bigint         REFERENCES surcharge (id),
    line_type     fee_line_type  NOT NULL,
    description   varchar(150)   NOT NULL,
    amount        numeric(18,2)  NOT NULL
);
CREATE INDEX ix_order_fee_line_order ON order_fee_line (order_id);
CREATE INDEX ix_order_fee_line_surcharge ON order_fee_line (surcharge_id);

CREATE TABLE order_change_request (
    id            bigint         PRIMARY KEY,
    order_id      bigint         NOT NULL REFERENCES shipment_order (id),
    requested_by  bigint         NOT NULL REFERENCES user_account (id),
    decided_by    bigint         REFERENCES user_account (id),
    request_type  change_type    NOT NULL,
    reason        varchar(255)   NOT NULL,
    change_detail jsonb,
    fee_diff      numeric(18,2),
    status        request_status NOT NULL,
    decided_at    timestamptz,
    decision_note varchar(255)
);
CREATE INDEX ix_order_change_request_order ON order_change_request (order_id);
CREATE INDEX ix_order_change_request_status ON order_change_request (status);

CREATE TABLE notification (
    id               bigint        PRIMARY KEY,
    order_id         bigint        REFERENCES shipment_order (id),
    recipient_type   varchar(10)   NOT NULL,
    channel          varchar(10)   NOT NULL,
    recipient_email  varchar(150),
    event_status     order_status  NOT NULL,
    status           notify_status NOT NULL,
    retry_count      smallint      NOT NULL,
    sent_at          timestamptz
);
CREATE INDEX ix_notification_order ON notification (order_id);
CREATE INDEX ix_notification_status ON notification (status);
