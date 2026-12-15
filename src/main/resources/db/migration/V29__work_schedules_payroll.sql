-- Staff schedules, leave and payroll.

CREATE TYPE schedule_status AS ENUM ('DRAFT', 'PUBLISHED', 'CANCELLED');
CREATE TYPE staff_type AS ENUM ('DRIVER', 'COURIER', 'HUB_OPERATOR', 'OTHER');
CREATE TYPE payroll_status AS ENUM ('DRAFT', 'CALCULATED', 'APPROVED', 'PAID', 'CLOSED');
CREATE TYPE item_type AS ENUM ('ORDER', 'TRIP', 'INCIDENT', 'BONUS', 'ALLOWANCE', 'PENALTY', 'COD_DEBT');

CREATE TABLE work_schedule (
    id           bigint          PRIMARY KEY,
    hub_id       bigint          NOT NULL REFERENCES hub (id),
    period_type  varchar(10)     NOT NULL,
    from_date    date            NOT NULL,
    to_date      date            NOT NULL,
    version_no   int             NOT NULL,
    status       schedule_status NOT NULL,
    published_at timestamptz
);
CREATE INDEX ix_work_schedule_hub_period ON work_schedule (hub_id, from_date, to_date);

CREATE TABLE shift (
    id          bigint       PRIMARY KEY,
    schedule_id bigint       NOT NULL REFERENCES work_schedule (id),
    staff_id    bigint       NOT NULL REFERENCES staff_profile (id),
    work_date   date         NOT NULL,
    shift_code  varchar(10)  NOT NULL,
    start_time  time         NOT NULL,
    end_time    time         NOT NULL
);
CREATE INDEX ix_shift_schedule ON shift (schedule_id);
CREATE INDEX ix_shift_staff_date ON shift (staff_id, work_date);

CREATE TABLE leave_request (
    id          bigint         PRIMARY KEY,
    staff_id    bigint         NOT NULL REFERENCES staff_profile (id),
    decided_by  bigint         REFERENCES user_account (id),
    from_date   date           NOT NULL,
    to_date     date           NOT NULL,
    reason      varchar(255)   NOT NULL,
    status      request_status NOT NULL
);
CREATE INDEX ix_leave_request_staff ON leave_request (staff_id);
CREATE INDEX ix_leave_request_status ON leave_request (status);

CREATE TABLE shift_swap_request (
    id           bigint         PRIMARY KEY,
    from_shift_id bigint         NOT NULL REFERENCES shift (id),
    to_shift_id   bigint         NOT NULL REFERENCES shift (id),
    decided_by    bigint         REFERENCES user_account (id),
    peer_agreed   boolean        NOT NULL,
    status        request_status NOT NULL
);
CREATE INDEX ix_shift_swap_request_from_shift ON shift_swap_request (from_shift_id);
CREATE INDEX ix_shift_swap_request_to_shift ON shift_swap_request (to_shift_id);
CREATE INDEX ix_shift_swap_request_status ON shift_swap_request (status);

CREATE TABLE pay_policy (
    id              bigint         PRIMARY KEY,
    staff_type      staff_type     NOT NULL,
    effective_from  date           NOT NULL,
    effective_to    date,
    per_order_amount numeric(18,2) NOT NULL,
    per_trip_amount numeric(18,2)  NOT NULL,
    bonus_rule      jsonb,
    allowance_rule  jsonb,
    penalty_rule    jsonb
);

CREATE TABLE payroll_period (
    id          bigint         PRIMARY KEY,
    period_type varchar(10)    NOT NULL,
    from_date   date           NOT NULL,
    to_date     date           NOT NULL,
    status      payroll_status NOT NULL,
    closed_at   timestamptz
);

CREATE TABLE payroll_line (
    id              bigint         PRIMARY KEY,
    period_id       bigint         NOT NULL REFERENCES payroll_period (id),
    staff_id        bigint         NOT NULL REFERENCES staff_profile (id),
    pay_policy_id   bigint         NOT NULL REFERENCES pay_policy (id),
    order_amount    numeric(18,2)  NOT NULL,
    trip_amount     numeric(18,2)  NOT NULL,
    bonus_amount    numeric(18,2)  NOT NULL,
    allowance_amount numeric(18,2) NOT NULL,
    penalty_amount  numeric(18,2)  NOT NULL,
    cod_debt_deduct numeric(18,2)  NOT NULL,
    net_pay         numeric(18,2)  NOT NULL,
    paid_at         timestamptz,
    payment_ref     varchar(50)
);
CREATE INDEX ix_payroll_line_period ON payroll_line (period_id);
CREATE INDEX ix_payroll_line_staff ON payroll_line (staff_id);
CREATE INDEX ix_payroll_line_policy ON payroll_line (pay_policy_id);

CREATE TABLE payroll_line_item (
    id            bigint         PRIMARY KEY,
    payroll_line_id bigint       NOT NULL REFERENCES payroll_line (id),
    order_id      bigint         REFERENCES shipment_order (id),
    trip_id       bigint         REFERENCES trip (id),
    incident_id   bigint         REFERENCES incident (id),
    item_type     item_type      NOT NULL,
    amount        numeric(18,2)  NOT NULL
);
CREATE INDEX ix_payroll_line_item_line ON payroll_line_item (payroll_line_id);
CREATE INDEX ix_payroll_line_item_order ON payroll_line_item (order_id);
CREATE INDEX ix_payroll_line_item_trip ON payroll_line_item (trip_id);
CREATE INDEX ix_payroll_line_item_incident ON payroll_line_item (incident_id);

CREATE TABLE payroll_adjustment (
    id             bigint         PRIMARY KEY,
    payroll_line_id bigint        NOT NULL REFERENCES payroll_line (id),
    created_by     bigint         NOT NULL REFERENCES user_account (id),
    amount         numeric(18,2)  NOT NULL,
    reason         varchar(255)   NOT NULL
);
CREATE INDEX ix_payroll_adjustment_line ON payroll_adjustment (payroll_line_id);
