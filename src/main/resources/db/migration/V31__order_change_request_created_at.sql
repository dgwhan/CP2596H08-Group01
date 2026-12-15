ALTER TABLE order_change_request
    ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();
