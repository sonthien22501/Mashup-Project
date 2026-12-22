ALTER TABLE itineraries ADD COLUMN short_code VARCHAR(16);

UPDATE itineraries
SET short_code = 'TP-' || UPPER(SUBSTRING(REPLACE(CAST(trip_id AS VARCHAR(36)), '-', ''), 1, 6))
WHERE short_code IS NULL;

ALTER TABLE itineraries ALTER COLUMN short_code SET NOT NULL;

CREATE UNIQUE INDEX idx_itineraries_short_code ON itineraries (short_code);
