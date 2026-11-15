CREATE TABLE bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    public_reference VARCHAR(16) NOT NULL UNIQUE,
    listing_id UUID NOT NULL REFERENCES charger_listings(id),
    owner_user_id UUID NOT NULL REFERENCES app_users(id),
    driver_user_id UUID NOT NULL REFERENCES app_users(id),
    user_vehicle_id UUID NOT NULL REFERENCES user_vehicles(id),
    vehicle_model_year_id UUID NOT NULL REFERENCES vehicle_model_years(id),
    availability_id UUID NOT NULL REFERENCES charger_availability(id),
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    start_at TIMESTAMPTZ NOT NULL,
    end_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(30) NOT NULL CHECK (status IN (
        'PENDING_OWNER', 'AWAITING_PAYMENT', 'CONFIRMED', 'ARRIVED', 'IN_PROGRESS',
        'COMPLETED', 'CANCELLED', 'REJECTED', 'EXPIRED', 'REFUND_PENDING', 'REFUNDED', 'DISPUTED'
    )),
    quoted_hourly_price_paise BIGINT NOT NULL CHECK (quoted_hourly_price_paise BETWEEN 0 AND 100000000),
    quoted_total_paise BIGINT NOT NULL CHECK (quoted_total_paise >= 0),
    reservation_expires_at TIMESTAMPTZ NOT NULL,
    payment_due_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (end_at > start_at),
    CHECK (driver_user_id <> owner_user_id),
    UNIQUE (driver_user_id, idempotency_key)
);

CREATE INDEX bookings_listing_overlap_idx ON bookings(listing_id, start_at, end_at)
    WHERE status IN ('PENDING_OWNER', 'AWAITING_PAYMENT', 'CONFIRMED', 'ARRIVED', 'IN_PROGRESS');
CREATE INDEX bookings_driver_history_idx ON bookings(driver_user_id, created_at DESC);
CREATE INDEX bookings_owner_history_idx ON bookings(owner_user_id, created_at DESC);
CREATE INDEX bookings_expiry_idx ON bookings(reservation_expires_at)
    WHERE status IN ('PENDING_OWNER', 'AWAITING_PAYMENT');

CREATE TABLE booking_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id),
    actor_user_id UUID REFERENCES app_users(id),
    actor_role VARCHAR(20) NOT NULL CHECK (actor_role IN ('DRIVER', 'OWNER', 'SYSTEM', 'ADMIN')),
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    note VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX booking_events_booking_idx ON booking_events(booking_id, created_at, id);
