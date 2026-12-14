-- SND-1: Sender tự đăng ký, phải xác thực email trước khi đăng nhập.
-- Tài khoản có sẵn và tài khoản do Admin tạo coi như đã xác thực (DEFAULT now()).
ALTER TABLE user_account
    ADD COLUMN email_verified_at timestamptz DEFAULT now(),
    ADD COLUMN verify_token_hash varchar(64),
    ADD COLUMN verify_expires_at timestamptz;

CREATE UNIQUE INDEX uq_user_account_verify_token ON user_account (verify_token_hash)
    WHERE verify_token_hash IS NOT NULL;
