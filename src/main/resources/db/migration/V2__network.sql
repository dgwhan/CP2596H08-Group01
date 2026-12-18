-- =====================================================================
-- V2__network.sql
-- Module: Network, hubs, administrative units, pricing zones & routes (ADM-1)
-- =====================================================================

CREATE TYPE hub_type       AS ENUM ('PICKUP', 'TRANSIT', 'DELIVERY');
CREATE TYPE network_status AS ENUM ('DRAFT', 'PUBLISHED', 'SUPERSEDED');
CREATE TYPE transport_mode AS ENUM ('ROAD');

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

CREATE TABLE ward_catalog (
    id           bigint        PRIMARY KEY,
    province_id  bigint        NOT NULL REFERENCES province (id),
    zone_id      bigint        REFERENCES pricing_zone (id),
    code         varchar(10)   NOT NULL,
    name         varchar(100)  NOT NULL,
    is_remote    boolean       NOT NULL DEFAULT false,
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
    published_by    bigint          REFERENCES user_account (id),
    published_at    timestamptz,
    created_at      timestamptz     NOT NULL DEFAULT now(),
    updated_at      timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT uq_network_version_no UNIQUE (version_no),
    CONSTRAINT ck_network_version_published
        CHECK (status = 'DRAFT' OR published_at IS NOT NULL)
);
CREATE INDEX ix_network_version_published_by ON network_version (published_by);
CREATE UNIQUE INDEX uq_network_version_one_draft
    ON network_version ((1)) WHERE status = 'DRAFT';
CREATE UNIQUE INDEX uq_network_version_effective
    ON network_version (effective_from) WHERE status <> 'DRAFT';

CREATE TABLE transit_route (
    id                  bigint          PRIMARY KEY,
    network_version_id  bigint          NOT NULL REFERENCES network_version (id),
    from_hub_id         bigint          NOT NULL REFERENCES hub (id),
    to_hub_id           bigint          NOT NULL REFERENCES hub (id),
    transport_mode      transport_mode  NOT NULL,
    distance_km         numeric(8,2)    NOT NULL,
    est_minutes         int             NOT NULL,
    is_active           boolean         NOT NULL DEFAULT true,
    created_at          timestamptz     NOT NULL DEFAULT now(),
    updated_at          timestamptz     NOT NULL DEFAULT now(),
    CONSTRAINT ck_transit_route_hubs     CHECK (from_hub_id <> to_hub_id),
    CONSTRAINT ck_transit_route_distance CHECK (distance_km > 0),
    CONSTRAINT ck_transit_route_minutes  CHECK (est_minutes > 0),
    CONSTRAINT uq_transit_route_version_hubs_mode
        UNIQUE (network_version_id, from_hub_id, to_hub_id, transport_mode)
);
CREATE INDEX ix_transit_route_from ON transit_route (from_hub_id);
CREATE INDEX ix_transit_route_to   ON transit_route (to_hub_id);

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
