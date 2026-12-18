-- =====================================================================
-- V1__init_account.sql
-- Core extensions, ID sequence, roles, user accounts, audit log & settings
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE SEQUENCE app_id_seq START 1000;

CREATE TYPE user_status AS ENUM ('ACTIVE', 'LOCKED', 'DISABLED');

CREATE TABLE role (
    id          bigint        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code        varchar(20)   NOT NULL,
    name        varchar(100)  NOT NULL,
    created_at  timestamptz   NOT NULL DEFAULT now(),
    updated_at  timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_role_code UNIQUE (code)
);

CREATE TABLE user_account (
    id                   bigint        PRIMARY KEY,
    role_id              bigint        NOT NULL REFERENCES role (id),
    customer_id          bigint,       -- NULL = internal staff account; FK added in V4
    email                varchar(150)  NOT NULL,
    password_hash        varchar(100)  NOT NULL,
    phone                varchar(20),
    status               user_status   NOT NULL DEFAULT 'ACTIVE',
    lock_reason          varchar(255),
    locked_at            timestamptz,
    last_login_at        timestamptz,
    failed_login_count   smallint      NOT NULL DEFAULT 0,
    must_change_password boolean       NOT NULL DEFAULT false,
    email_verified_at    timestamptz   DEFAULT now(),
    verify_token_hash    varchar(64),
    verify_expires_at    timestamptz,
    created_at           timestamptz   NOT NULL DEFAULT now(),
    updated_at           timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_account_email  UNIQUE (email),
    CONSTRAINT ck_user_account_failed CHECK (failed_login_count >= 0),
    CONSTRAINT ck_user_account_locked CHECK (status <> 'LOCKED' OR locked_at IS NOT NULL)
);
CREATE INDEX ix_user_account_role     ON user_account (role_id);
CREATE INDEX ix_user_account_customer ON user_account (customer_id);
CREATE UNIQUE INDEX uq_user_account_verify_token ON user_account (verify_token_hash)
    WHERE verify_token_hash IS NOT NULL;

CREATE TABLE audit_log (
    id           bigint       PRIMARY KEY,
    actor_id     bigint       REFERENCES user_account (id),
    entity_type  varchar(50)  NOT NULL,
    entity_id    bigint,
    action       varchar(30)  NOT NULL,
    old_value    jsonb,
    new_value    jsonb,
    created_at   timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_log_actor   ON audit_log (actor_id);
CREATE INDEX ix_audit_log_entity  ON audit_log (entity_type, entity_id);
CREATE INDEX ix_audit_log_created ON audit_log (created_at);

CREATE TABLE system_setting (
    id           bigint        PRIMARY KEY,
    key          varchar(30)   NOT NULL,
    value        varchar(50)   NOT NULL,
    description  varchar(255),
    updated_by   bigint        REFERENCES user_account (id),
    created_at   timestamptz   NOT NULL DEFAULT now(),
    updated_at   timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_system_setting_key UNIQUE (key),
    CONSTRAINT ck_payroll_cod_deduct_max_pct
        CHECK (key <> 'payroll.cod_deduct_max_pct' OR (value ~ '^[0-9]+$' AND value::int BETWEEN 0 AND 100))
);

