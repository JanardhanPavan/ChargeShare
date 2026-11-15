CREATE TABLE charger_availability (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id UUID NOT NULL REFERENCES charger_listings(id) ON DELETE CASCADE,
    start_at TIMESTAMPTZ NOT NULL,
    end_at TIMESTAMPTZ NOT NULL,
    minimum_duration_minutes SMALLINT NOT NULL DEFAULT 30 CHECK (minimum_duration_minutes BETWEEN 15 AND 240),
    maximum_duration_minutes SMALLINT NOT NULL DEFAULT 240 CHECK (maximum_duration_minutes BETWEEN 15 AND 1440),
    duration_step_minutes SMALLINT NOT NULL DEFAULT 30 CHECK (duration_step_minutes BETWEEN 15 AND 60),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (end_at > start_at),
    CHECK (end_at <= start_at + INTERVAL '24 hours'),
    CHECK (minimum_duration_minutes <= maximum_duration_minutes),
    CHECK (MOD(maximum_duration_minutes - minimum_duration_minutes, duration_step_minutes) = 0)
);

CREATE INDEX charger_availability_window_idx ON charger_availability(listing_id, start_at, end_at);
