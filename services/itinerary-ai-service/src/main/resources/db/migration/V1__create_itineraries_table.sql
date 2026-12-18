CREATE TABLE itineraries (
    trip_id UUID PRIMARY KEY,
    origin VARCHAR(255) NOT NULL,
    destination VARCHAR(255) NOT NULL,
    trip_date DATE NOT NULL,
    destination_timezone VARCHAR(64) NOT NULL,
    country_code VARCHAR(8) NOT NULL,
    travel_mode VARCHAR(32) NOT NULL,
    target_lang VARCHAR(8) NOT NULL,
    budget_eur DOUBLE PRECISION NOT NULL,
    total_estimated_cost_eur DOUBLE PRECISION NOT NULL,
    generation_mode VARCHAR(32) NOT NULL,
    summary TEXT,
    weather_advisory TEXT,
    bike_advisory TEXT,
    transit_json TEXT,
    weather_json TEXT,
    places_json TEXT NOT NULL,
    items_json TEXT NOT NULL,
    status VARCHAR(16) NOT NULL,
    warnings_json TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_itineraries_destination_date ON itineraries (destination, trip_date);
