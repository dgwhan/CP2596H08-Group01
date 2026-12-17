CREATE TABLE user_notification (
    id         bigint       PRIMARY KEY,
    user_id    bigint       NOT NULL REFERENCES user_account (id),
    type       varchar(30)  NOT NULL,
    ref_type   varchar(30),
    ref_id     bigint,
    message    varchar(255) NOT NULL,
    read_at    timestamptz,
    created_at timestamptz  NOT NULL DEFAULT now()
);

INSERT INTO system_setting (id, key, value, description)
VALUES (nextval('app_id_seq'), 'DOC_WARNING_DAYS', '30', 'Days before document expiry to warn')
ON CONFLICT (key) DO NOTHING;