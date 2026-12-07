-- =====================================================================
-- V5__pricing_order.sql
-- Module: Bảng giá, phụ phí, đơn hàng
-- Bảng: price_table, price_rate, surcharge, shipment_order,
--       order_item, waybill_sequence
-- id do ứng dụng sinh; updated_at do ứng dụng cập nhật.
-- ward = ward_catalog, pricing_zone/customer/contract/pickup_address từ V1, V3.
-- =====================================================================

CREATE TYPE service_type    AS ENUM ('STANDARD', 'EXPRESS');
CREATE TYPE price_status    AS ENUM ('DRAFT', 'ACTIVE', 'EXPIRED');
CREATE TYPE calc_type       AS ENUM ('FIXED', 'PERCENT');
CREATE TYPE fee_settlement  AS ENUM ('SENDER_PAY', 'RECEIVER_PAY');
CREATE TYPE order_status    AS ENUM (
    'PENDING', 'CONFIRMED', 'PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY',
    'DELIVERED', 'DELIVERY_FAILED', 'RETURNING', 'RETURNED', 'CANCELLED', 'REJECTED'
);

-- ---------- Bảng giá ----------
CREATE TABLE price_table (
    id                 bigint        PRIMARY KEY,
    code               varchar(30)   NOT NULL,
    name               varchar(150)  NOT NULL,
    status             price_status  NOT NULL DEFAULT 'DRAFT',
    effective_from     date          NOT NULL,
    effective_to       date,
    volumetric_divisor int           NOT NULL,
    created_at         timestamptz   NOT NULL DEFAULT now(),
    updated_at         timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_price_table_code UNIQUE (code),
    CONSTRAINT ck_price_table_dates   CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CONSTRAINT ck_price_table_divisor CHECK (volumetric_divisor > 0)
);

-- FK nợ từ V3 (hợp đồng áp dụng bảng giá)
ALTER TABLE contract ADD COLUMN price_table_id bigint REFERENCES price_table (id);
CREATE INDEX ix_contract_price_table ON contract (price_table_id);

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
    CONSTRAINT ck_price_rate_price  CHECK (base_price >= 0 AND (extra_price_per_kg IS NULL OR extra_price_per_kg >= 0)),
    CONSTRAINT uq_price_rate UNIQUE (price_table_id, from_zone_id, to_zone_id, service_type, weight_from_kg)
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

-- ---------- Số vận đơn ----------
-- Mỗi ngày một dòng; cấp số: UPDATE ... SET last_value = last_value + 1 RETURNING last_value.
CREATE TABLE waybill_sequence (
    id          bigint       PRIMARY KEY,
    seq_date    date         NOT NULL,
    last_value  bigint       NOT NULL DEFAULT 0,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uq_waybill_sequence_date UNIQUE (seq_date),
    CONSTRAINT ck_waybill_sequence_value CHECK (last_value >= 0)
);

-- ---------- Đơn hàng ----------
CREATE TABLE shipment_order (
    id                    bigint          PRIMARY KEY,
    customer_id           bigint          NOT NULL REFERENCES customer (id),
    contract_id           bigint          NOT NULL REFERENCES contract (id),
    price_table_id        bigint          NOT NULL REFERENCES price_table (id),
    pickup_address_id     bigint          REFERENCES pickup_address (id),
    pickup_ward_id        bigint          NOT NULL REFERENCES ward_catalog (id),
    delivery_ward_id      bigint          NOT NULL REFERENCES ward_catalog (id),
    from_zone_id          bigint          NOT NULL REFERENCES pricing_zone (id),
    to_zone_id            bigint          NOT NULL REFERENCES pricing_zone (id),
    created_by            bigint          NOT NULL REFERENCES user_account (id),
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
    cod_amount            numeric(18,2)   NOT NULL DEFAULT 0,
    shipping_fee          numeric(18,2)   NOT NULL DEFAULT 0,
    surcharge_total       numeric(18,2)   NOT NULL DEFAULT 0,
    discount_amount       numeric(18,2)   NOT NULL DEFAULT 0,
    total_fee             numeric(18,2)   NOT NULL DEFAULT 0,
    fee_settlement        fee_settlement  NOT NULL,
    failed_attempts       smallint        NOT NULL DEFAULT 0,
    hold_from_recon       boolean         NOT NULL DEFAULT false,
    created_at            timestamptz     NOT NULL DEFAULT now(),
    updated_at            timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT uq_shipment_order_waybill UNIQUE (waybill_no),
    CONSTRAINT ck_shipment_order_package CHECK (package_count > 0),
    CONSTRAINT ck_shipment_order_weight  CHECK (actual_weight_kg >= 0 AND chargeable_weight_kg >= 0),
    CONSTRAINT ck_shipment_order_money   CHECK (cod_amount >= 0 AND shipping_fee >= 0 AND surcharge_total >= 0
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