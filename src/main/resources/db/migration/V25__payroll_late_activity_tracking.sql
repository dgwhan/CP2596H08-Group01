ALTER TABLE delivery_attempt
    ADD COLUMN recorded_at timestamptz;

UPDATE delivery_attempt
SET recorded_at = attempted_at
WHERE recorded_at IS NULL;

ALTER TABLE delivery_attempt
    ALTER COLUMN recorded_at SET DEFAULT current_timestamp,
    ALTER COLUMN recorded_at SET NOT NULL;

CREATE INDEX ix_delivery_attempt_recorded_at ON delivery_attempt (recorded_at);
