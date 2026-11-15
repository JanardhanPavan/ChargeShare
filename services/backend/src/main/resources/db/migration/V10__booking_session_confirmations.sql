ALTER TABLE bookings
    ADD COLUMN driver_arrived_at TIMESTAMPTZ,
    ADD COLUMN owner_arrived_at TIMESTAMPTZ,
    ADD COLUMN session_started_at TIMESTAMPTZ,
    ADD COLUMN driver_completed_at TIMESTAMPTZ,
    ADD COLUMN owner_completed_at TIMESTAMPTZ;

ALTER TABLE bookings ADD CONSTRAINT booking_session_state_consistency CHECK (
    (driver_arrived_at IS NULL OR status IN ('CONFIRMED', 'ARRIVED', 'IN_PROGRESS', 'COMPLETED')) AND
    (owner_arrived_at IS NULL OR status IN ('CONFIRMED', 'ARRIVED', 'IN_PROGRESS', 'COMPLETED')) AND
    (session_started_at IS NULL OR status IN ('IN_PROGRESS', 'COMPLETED')) AND
    (driver_completed_at IS NULL OR status IN ('IN_PROGRESS', 'COMPLETED')) AND
    (owner_completed_at IS NULL OR status IN ('IN_PROGRESS', 'COMPLETED'))
);
