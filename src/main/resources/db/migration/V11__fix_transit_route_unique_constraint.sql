
BEGIN;

-- Remove the old constraint that does not include transport_mode
ALTER TABLE transit_route
DROP CONSTRAINT uq_transit_route;

-- Ensure the new constraint exists
-- It was already created by V9, so do not recreate it.

COMMIT;
