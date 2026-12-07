-- =====================================================================
-- V2__network.sql  
-- Module: Mạng lưới bưu cục và vùng phục vụ (ADM-1)
-- id do ứng dụng sinh; updated_at do ứng dụng cập nhật.
-- network_version.published_by: FK thêm ở V2 (user_account tạo sau).
-- =====================================================================

CREATE TYPE hub_type AS ENUM ('PICKUP', 'TRANSIT', 'DELIVERY');

CREATE TYPE network_status AS ENUM ('DRAFT', 'PUBLISHED', 'SUPERSEDED');

CREATE TABLE province (
    id          bigint        PRIMARY KEY,
    code        varchar(10)   NOT NULL,
    name        varchar(100)  NOT NULL,
    created_at  timestamptz   NOT NULL DEFAULT now(),
    updated_at  timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_province_code UNIQUE (code)
);

CREATE TABLE pricing_zone (
    id          bigint        PRIMARY KEY,
    code        varchar(20)   NOT NULL,
    name        varchar(100)  NOT NULL,
    created_at  timestamptz   NOT NULL DEFAULT now(),
    updated_at  timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_pricing_zone_code UNIQUE (code)
);

-- zone_id cho phép NULL: import danh mục xảy ra trước bước gán vùng giá.
CREATE TABLE ward_catalog (
    id           bigint        PRIMARY KEY,
    province_id  bigint        NOT NULL REFERENCES province (id),
    zone_id      bigint        REFERENCES pricing_zone (id),
    code         varchar(10)   NOT NULL,
    name         varchar(100)  NOT NULL,
    is_active    boolean       NOT NULL DEFAULT true,
    created_at   timestamptz   NOT NULL DEFAULT now(),
    updated_at   timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_ward_catalog_province_code UNIQUE (province_id, code)
);
CREATE INDEX ix_ward_catalog_zone ON ward_catalog (zone_id);

CREATE TABLE hub (
    id             bigint        PRIMARY KEY,
    province_id    bigint        NOT NULL REFERENCES province (id),
    code           varchar(20)   NOT NULL,
    name           varchar(150)  NOT NULL,
    hub_type       hub_type      NOT NULL,
    address_line   varchar(255)  NOT NULL,
    phone          varchar(20),
    working_hours  varchar(100),
    is_active      boolean       NOT NULL DEFAULT true,
    created_at     timestamptz   NOT NULL DEFAULT now(),
    updated_at     timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_hub_code UNIQUE (code)
);
CREATE INDEX ix_hub_province ON hub (province_id);

CREATE TABLE network_version (
    id              bigint          PRIMARY KEY,
    version_no      int             NOT NULL,
    effective_from  date            NOT NULL,
    status          network_status  NOT NULL DEFAULT 'DRAFT',
    published_by    bigint,
    published_at    timestamptz,
    created_at      timestamptz     NOT NULL DEFAULT now(),
    updated_at      timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT uq_network_version_no UNIQUE (version_no),
    CONSTRAINT ck_network_version_published
        CHECK (status = 'DRAFT' OR published_at IS NOT NULL)
);
-- Chỉ một bản nháp tại một thời điểm.
CREATE UNIQUE INDEX uq_network_version_one_draft
    ON network_version ((1)) WHERE status = 'DRAFT';
-- Hai phiên bản đã công bố không trùng ngày hiệu lực.
CREATE UNIQUE INDEX uq_network_version_effective
    ON network_version (effective_from) WHERE status <> 'DRAFT';

CREATE TABLE transit_route (
    id                  bigint        PRIMARY KEY,
    network_version_id  bigint        NOT NULL REFERENCES network_version (id),
    from_hub_id         bigint        NOT NULL REFERENCES hub (id),
    to_hub_id           bigint        NOT NULL REFERENCES hub (id),
    distance_km         numeric(8,2)  NOT NULL,
    est_minutes         int           NOT NULL,
    is_active           boolean       NOT NULL DEFAULT true,
    created_at          timestamptz   NOT NULL DEFAULT now(),
    updated_at          timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT ck_transit_route_hubs     CHECK (from_hub_id <> to_hub_id),
    CONSTRAINT ck_transit_route_distance CHECK (distance_km > 0),
    CONSTRAINT ck_transit_route_minutes  CHECK (est_minutes > 0),
    CONSTRAINT uq_transit_route UNIQUE (network_version_id, from_hub_id, to_hub_id)
);
CREATE INDEX ix_transit_route_from ON transit_route (from_hub_id);
CREATE INDEX ix_transit_route_to   ON transit_route (to_hub_id);

-- Trong một phiên bản, mỗi xã/phường chỉ thuộc một bưu cục.
CREATE TABLE service_area (
    id                  bigint       PRIMARY KEY,
    network_version_id  bigint       NOT NULL REFERENCES network_version (id),
    ward_id             bigint       NOT NULL REFERENCES ward_catalog (id),
    hub_id              bigint       NOT NULL REFERENCES hub (id),
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uq_service_area_ward UNIQUE (network_version_id, ward_id)
);
CREATE INDEX ix_service_area_hub  ON service_area (hub_id);
CREATE INDEX ix_service_area_ward ON service_area (ward_id);