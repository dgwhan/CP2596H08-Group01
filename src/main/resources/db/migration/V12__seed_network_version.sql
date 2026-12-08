
BEGIN;

INSERT INTO network_version (
    id,
    version_no,
    effective_from,
    status,
    published_by,
    published_at
)
VALUES (
    1,
    1,
    DATE '2026-12-08',
    'PUBLISHED',
    NULL,
    now()
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM network_version
        WHERE id = 1
          AND version_no = 1
          AND status = 'PUBLISHED'
          AND published_at IS NOT NULL
    ) THEN
        RAISE EXCEPTION
            'Network version seed validation failed';
    END IF;
END $$;

COMMIT;
