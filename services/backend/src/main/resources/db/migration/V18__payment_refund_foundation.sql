CREATE TABLE payment_refund_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_attempt_id UUID NOT NULL REFERENCES payment_attempts(id),
    requested_by_user_id UUID NOT NULL REFERENCES app_users(id),
    reviewed_by_user_id UUID REFERENCES app_users(id),
    provider VARCHAR(30) NOT NULL,
    provider_refund_reference VARCHAR(160) UNIQUE,
    idempotency_key VARCHAR(128) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    currency CHAR(3) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    status VARCHAR(30) NOT NULL CHECK (status IN (
        'REQUESTED', 'APPROVED', 'REJECTED', 'PROCESSING', 'COMPLETED', 'FAILED'
    )),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (payment_attempt_id, idempotency_key),
    CHECK (length(trim(reason)) > 0)
);

CREATE INDEX payment_refund_requests_queue_idx ON payment_refund_requests(status, created_at)
    WHERE status IN ('REQUESTED', 'APPROVED', 'PROCESSING');
