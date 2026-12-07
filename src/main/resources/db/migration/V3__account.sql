-- =====================================================================
-- V3__account.sql
-- Module: Tài khoản, vai trò, nhật ký, cấu hình hệ thống
-- role giữ identity; các bảng còn lại id do ứng dụng sinh.
-- user_account.customer_id: FK thêm ở V3 (customer tạo sau).
-- =====================================================================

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
    id                  bigint        PRIMARY KEY,
    role_id             bigint        NOT NULL REFERENCES role (id),
    customer_id         bigint,       -- NULL = tài khoản nội bộ
    email               varchar(150)  NOT NULL,
    password_hash       varchar(100)  NOT NULL,
    phone               varchar(20),
    status              user_status   NOT NULL DEFAULT 'ACTIVE',
    lock_reason         varchar(255),
    locked_at           timestamptz,
    last_login_at       timestamptz,
    failed_login_count  smallint      NOT NULL DEFAULT 0,
    created_at          timestamptz   NOT NULL DEFAULT now(),
    updated_at          timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_account_email  UNIQUE (email),
    CONSTRAINT ck_user_account_failed CHECK (failed_login_count >= 0),
    CONSTRAINT ck_user_account_locked CHECK (status <> 'LOCKED' OR locked_at IS NOT NULL)
);
CREATE INDEX ix_user_account_role     ON user_account (role_id);
CREATE INDEX ix_user_account_customer ON user_account (customer_id);

CREATE TABLE staff_profile (
    id          bigint       PRIMARY KEY,
    user_id     bigint       REFERENCES user_account (id),
    hub_id      bigint       NOT NULL REFERENCES hub (id),
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uq_staff_profile_user UNIQUE (user_id)
);
CREATE INDEX ix_staff_profile_hub ON staff_profile (hub_id);

-- Chỉ ghi thêm, không sửa nên không có updated_at.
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
    CONSTRAINT uq_system_setting_key UNIQUE (key)
);

-- FK nợ từ V1
ALTER TABLE network_version
    ADD CONSTRAINT fk_network_version_published_by
    FOREIGN KEY (published_by) REFERENCES user_account (id);
CREATE INDEX ix_network_version_published_by ON network_version (published_by);