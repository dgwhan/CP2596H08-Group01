-- =====================================================================
-- V5__pricing_order.sql
-- Module: Price tables, price rates, surcharges, pricing guards & shipment orders
-- =====================================================================

CREATE TYPE service_type    AS ENUM ('STANDARD', 'EXPRESS');
CREATE TYPE price_status    AS ENUM ('DRAFT', 'ACTIVE', 'EXPIRED');
CREATE TYPE calc_type       AS ENUM ('FIXED', 'PERCENT');
CREATE TYPE fee_settlement  AS ENUM ('SENDER_PAY', 'RECEIVER_PAY');
CREATE TYPE order_status    AS ENUM (
    'DRAFT', 'PENDING', 'CONFIRMED', 'PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY',
    'DELIVERED', 'DELIVERY_FAILED', 'RETURNING', 'RETURNED', 'CANCELLED', 'REJECTED'
);
CREATE TYPE fee_line_type   AS ENUM ('BASE', 'SURCHARGE', 'DISCOUNT', 'OTHER');
CREATE TYPE change_type     AS ENUM ('ADDRESS', 'RECIPIENT', 'PICKUP_DATE', 'CANCEL', 'OTHER');
CREATE TYPE notify_status   AS ENUM ('PENDING', 'SENT', 'FAILED');
CREATE TYPE request_status  AS ENUM ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED');

CREATE SEQUENCE waybill_no_seq;

-- ---------- Pricing ----------
CREATE TABLE price_table (
    id                 bigint        PRIMARY KEY,
    code               varchar(30)   NOT NULL,
    name               varchar(150)  NOT NULL,
    status             price_status  NOT NULL DEFAULT 'DRAFT',
    effective_from     date          NOT NULL,
    effective_to       date,
    volumetric_divisor int           NOT NULL,
    is_public          boolean       NOT NULL DEFAULT false,
    created_at         timestamptz   NOT NULL DEFAULT now(),
    updated_at         timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_price_table_code    UNIQUE (code),
    CONSTRAINT ck_price_table_dates   CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CONSTRAINT ck_price_table_divisor CHECK (volumetric_divisor > 0)
);

ALTER TABLE contract ADD COLUMN price_table_id bigint REFERENCES price_table (id);
CREATE INDEX ix_contract_price_table ON contract (price_table_id);

CREATE TABLE contract_scope (
    id           bigint        PRIMARY KEY,
    contract_id  bigint        NOT NULL REFERENCES contract (id),
    province_id  bigint        REFERENCES province (id),
    service_type service_type  NOT NULL
);
CREATE INDEX ix_contract_scope_contract ON contract_scope (contract_id);
CREATE INDEX ix_contract_scope_province ON contract_scope (province_id);

CREATE TABLE price_rate (
    id                  bigint         PRIMARY KEY,
    price_table_id      bigint         NOT NULL REFERENCES price_table (id),
    from_zone_id        bigint         NOT NULL REFERENCES pricing_zone (id),
    to_zone_id          bigint         NOT NULL REFERENCES pricing_zone (id),
    service_type        service_type   NOT NULL,
    weight_from_kg      numeric(8,3)   NOT NULL,
    weight_to_kg        numeric(8,3)   NOT NULL,
    base_price          numeric(18,2)  NOT NULL,
    extra_price_per_kg  numeric(18,2),
    created_at          timestamptz    NOT NULL DEFAULT now(),
    updated_at          timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT ck_price_rate_weight CHECK (weight_from_kg >= 0 AND weight_to_kg > weight_from_kg),
    CONSTRAINT ck_price_rate_price  CHECK (base_price > 0 AND (extra_price_per_kg IS NULL OR extra_price_per_kg >= 0)),
    CONSTRAINT uq_price_rate UNIQUE (price_table_id, from_zone_id, to_zone_id, service_type, weight_from_kg),
    CONSTRAINT ex_price_rate_weight_overlap EXCLUDE USING gist (
        price_table_id WITH =,
        from_zone_id WITH =,
        to_zone_id WITH =,
        service_type WITH =,
        numrange(weight_from_kg, weight_to_kg, '[)') WITH &&
    )
);
CREATE INDEX ix_price_rate_from ON price_rate (from_zone_id);
CREATE INDEX ix_price_rate_to   ON price_rate (to_zone_id);

CREATE TABLE surcharge (
    id              bigint         PRIMARY KEY,
    price_table_id  bigint         NOT NULL REFERENCES price_table (id),
    code            varchar(30)    NOT NULL,
    name            varchar(100)   NOT NULL,
    calc_type       calc_type      NOT NULL,
    value           numeric(18,4)  NOT NULL,
    condition_type  varchar(20),
    is_active       boolean        NOT NULL DEFAULT true,
    created_at      timestamptz    NOT NULL DEFAULT now(),
    updated_at      timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT uq_surcharge_code  UNIQUE (price_table_id, code),
    CONSTRAINT ck_surcharge_value CHECK (value >= 0)
);

-- Pricing immutability guards
CREATE OR REPLACE FUNCTION fn_assert_price_table_draft(p_price_table_id bigint) RETURNS void AS $$
DECLARE
    v_status price_status;
BEGIN
    IF current_setting('app.bypass_price_guard', true) = 'true' THEN
        RETURN;
    END IF;
    SELECT status INTO v_status FROM price_table WHERE id = p_price_table_id;
    IF v_status IS DISTINCT FROM 'DRAFT' THEN
        RAISE EXCEPTION 'Price table % is not in DRAFT status and cannot be modified; clone it into a new version instead', p_price_table_id
            USING ERRCODE = 'check_violation';
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION fn_guard_price_children() RETURNS trigger AS $$
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        PERFORM fn_assert_price_table_draft(OLD.price_table_id);
    END IF;
    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        PERFORM fn_assert_price_table_draft(NEW.price_table_id);
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_price_rate_guard
    BEFORE INSERT OR UPDATE OR DELETE ON price_rate
    FOR EACH ROW EXECUTE FUNCTION fn_guard_price_children();

CREATE TRIGGER trg_surcharge_guard
    BEFORE INSERT OR UPDATE OR DELETE ON surcharge
    FOR EACH ROW EXECUTE FUNCTION fn_guard_price_children();

CREATE OR REPLACE FUNCTION fn_guard_price_table() RETURNS trigger AS $$
BEGIN
    IF current_setting('app.bypass_price_guard', true) = 'true' THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    IF TG_OP = 'DELETE' THEN
        IF OLD.status <> 'DRAFT' THEN
            RAISE EXCEPTION 'Cannot delete a published price table (status: %)', OLD.status
                USING ERRCODE = 'check_violation';
        END IF;
        RETURN OLD;
    END IF;
    IF OLD.status = NEW.status THEN
        IF OLD.status <> 'DRAFT'
           AND (NEW.code, NEW.effective_from, NEW.volumetric_divisor)
               IS DISTINCT FROM (OLD.code, OLD.effective_from, OLD.volumetric_divisor) THEN
            RAISE EXCEPTION 'Cannot modify code, effective_from, or volumetric_divisor of a published price table'
                USING ERRCODE = 'check_violation';
        END IF;
    ELSIF NOT ((OLD.status = 'DRAFT'  AND NEW.status = 'ACTIVE')
            OR (OLD.status = 'ACTIVE' AND NEW.status = 'EXPIRED')) THEN
        RAISE EXCEPTION 'Invalid price table status transition: % -> %', OLD.status, NEW.status
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_price_table_guard
    BEFORE UPDATE OR DELETE ON price_table
    FOR EACH ROW EXECUTE FUNCTION fn_guard_price_table();

-- ---------- Orders ----------
CREATE TABLE shipment_order (
    id                    bigint          PRIMARY KEY,
    customer_id           bigint          NOT NULL REFERENCES customer (id),
    contract_id           bigint          REFERENCES contract (id),
    price_table_id        bigint          REFERENCES price_table (id),
    pickup_address_id     bigint          REFERENCES pickup_address (id),
    pickup_ward_id        bigint          NOT NULL REFERENCES ward_catalog (id),
    delivery_ward_id      bigint          NOT NULL REFERENCES ward_catalog (id),
    from_zone_id          bigint          NOT NULL REFERENCES pricing_zone (id),
    to_zone_id            bigint          NOT NULL REFERENCES pricing_zone (id),
    created_by            bigint          NOT NULL REFERENCES user_account (id),
    delivered_by          bigint          REFERENCES staff_profile (id),
    waybill_no            varchar(20)     NOT NULL,
    service_type          service_type    NOT NULL,
    status                order_status    NOT NULL DEFAULT 'PENDING',
    reject_reason         varchar(255),
    pickup_contact        varchar(150)    NOT NULL,
    pickup_phone          varchar(20)     NOT NULL,
    pickup_address_line   varchar(255)    NOT NULL,
    pickup_date           date            NOT NULL,
    pickup_slot           varchar(20),
    recipient_name        varchar(150)    NOT NULL,
    recipient_phone       varchar(20)     NOT NULL,
    delivery_address_line varchar(255)    NOT NULL,
    package_count         smallint        NOT NULL DEFAULT 1,
    actual_weight_kg      numeric(10,3)   NOT NULL,
    chargeable_weight_kg  numeric(10,3)   NOT NULL,
    is_fragile            boolean         NOT NULL DEFAULT false,
    cod_amount            numeric(18,2)   NOT NULL DEFAULT 0,
    shipping_fee          numeric(18,2)   NOT NULL DEFAULT 0,
    surcharge_total       numeric(18,2)   NOT NULL DEFAULT 0,
    discount_amount       numeric(18,2)   NOT NULL DEFAULT 0,
    total_fee             numeric(18,2)   NOT NULL DEFAULT 0,
    fee_settlement        fee_settlement  NOT NULL,
    failed_attempts       smallint        NOT NULL DEFAULT 0,
    hold_from_recon       boolean         NOT NULL DEFAULT false,
    promised_delivery_at  timestamptz,
    created_at            timestamptz     NOT NULL DEFAULT now(),
    updated_at            timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT uq_shipment_order_waybill  UNIQUE (waybill_no),
    CONSTRAINT ck_shipment_order_priced   CHECK (price_table_id IS NOT NULL OR status IN ('DRAFT', 'CANCELLED')),
    CONSTRAINT ck_shipment_order_package  CHECK (package_count > 0),
    CONSTRAINT ck_shipment_order_weight   CHECK (actual_weight_kg >= 0 AND chargeable_weight_kg >= 0),
    CONSTRAINT ck_shipment_order_money    CHECK (cod_amount >= 0 AND shipping_fee >= 0 AND surcharge_total >= 0
                                                 AND discount_amount >= 0 AND total_fee >= 0),
    CONSTRAINT ck_shipment_order_attempts CHECK (failed_attempts >= 0)
);
CREATE INDEX ix_shipment_order_customer   ON shipment_order (customer_id, created_at);
CREATE INDEX ix_shipment_order_contract   ON shipment_order (contract_id);
CREATE INDEX ix_shipment_order_price      ON shipment_order (price_table_id);
CREATE INDEX ix_shipment_order_pickup_adr ON shipment_order (pickup_address_id);
CREATE INDEX ix_shipment_order_pickup_wd  ON shipment_order (pickup_ward_id);
CREATE INDEX ix_shipment_order_deliv_wd   ON shipment_order (delivery_ward_id);
CREATE INDEX ix_shipment_order_from_zone  ON shipment_order (from_zone_id);
CREATE INDEX ix_shipment_order_to_zone    ON shipment_order (to_zone_id);
CREATE INDEX ix_shipment_order_created_by ON shipment_order (created_by);
CREATE INDEX ix_shipment_order_status     ON shipment_order (status);
CREATE INDEX ix_shipment_order_pickup_dt  ON shipment_order (pickup_date);

CREATE TABLE order_item (
    id              bigint         PRIMARY KEY,
    order_id        bigint         NOT NULL REFERENCES shipment_order (id),
    item_type       varchar(50)    NOT NULL,
    description     varchar(255),
    quantity        int            NOT NULL DEFAULT 1,
    weight_kg       numeric(10,3)  NOT NULL,
    length_cm       numeric(8,2)   NOT NULL,
    width_cm        numeric(8,2)   NOT NULL,
    height_cm       numeric(8,2)   NOT NULL,
    declared_value  numeric(18,2),
    created_at      timestamptz    NOT NULL DEFAULT now(),
    updated_at      timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT ck_order_item_quantity CHECK (quantity > 0),
    CONSTRAINT ck_order_item_weight   CHECK (weight_kg >= 0),
    CONSTRAINT ck_order_item_size     CHECK (length_cm > 0 AND width_cm > 0 AND height_cm > 0),
    CONSTRAINT ck_order_item_declared CHECK (declared_value IS NULL OR declared_value >= 0)
);
CREATE INDEX ix_order_item_order ON order_item (order_id);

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
CREATE INDEX ix_order_fee_line_order     ON order_fee_line (order_id);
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
    created_at    timestamptz    NOT NULL DEFAULT now(),
    decided_at    timestamptz,
    decision_note varchar(255)
);
CREATE INDEX ix_order_change_request_order  ON order_change_request (order_id);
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
CREATE INDEX ix_notification_order  ON notification (order_id);
CREATE INDEX ix_notification_status ON notification (status);
