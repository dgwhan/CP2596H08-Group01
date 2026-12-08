
BEGIN;

-- 1. Transport modes
CREATE TYPE transport_mode AS ENUM (
    'ROAD',
    'WATER',
    'RAIL'
);

-- 2. Add transport mode to transit route
-- transit_route is currently empty, so NOT NULL is safe.
ALTER TABLE transit_route
ADD COLUMN transport_mode transport_mode NOT NULL;

-- 3. Allow multiple transport modes between
-- the same pair of hubs in one network version.
ALTER TABLE transit_route
DROP CONSTRAINT IF EXISTS
    transit_route_network_version_id_from_hub_id_to_hub_id_key;

ALTER TABLE transit_route
ADD CONSTRAINT uq_transit_route_version_hubs_mode
UNIQUE (
    network_version_id,
    from_hub_id,
    to_hub_id,
    transport_mode
);

COMMIT;
