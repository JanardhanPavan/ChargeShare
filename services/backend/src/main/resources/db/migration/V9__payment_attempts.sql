CREATE TABLE payment_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id),
    provider VARCHAR(30) NOT NULL,
    provider_payment_reference VARCHAR(160) NOT NULL UNIQUE,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    amount_paise BIGINT NOT NULL CHECK (amount_paise >= 0),
    currency CHAR(3) NOT NULL,
    status VARCHAR(30) NOT NULL CHECK (status IN (
        'INITIATED', 'CAPTURED', 'FAILED', 'LATE_SUCCESS', 'DUPLICATE_SUCCESS'
    )),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (booking_id, idempotency_key)
);

CREATE INDEX payment_attempts_booking_idx ON payment_attempts(booking_id, created_at DESC);

CREATE TABLE payment_provider_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider VARCHAR(30) NOT NULL,
    provider_event_id VARCHAR(160) NOT NULL,
    payment_attempt_id UUID NOT NULL REFERENCES payment_attempts(id),
    payload_fingerprint CHAR(64) NOT NULL,
    outcome VARCHAR(30) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_event_id)
);
