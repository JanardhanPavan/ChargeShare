CREATE TABLE user_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_users(id),
    event_key VARCHAR(200) NOT NULL,
    event_type VARCHAR(60) NOT NULL,
    title VARCHAR(140) NOT NULL,
    message VARCHAR(500) NOT NULL,
    booking_id UUID REFERENCES bookings(id),
    payment_attempt_id UUID REFERENCES payment_attempts(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    read_at TIMESTAMPTZ,
    UNIQUE (user_id, event_key)
);

CREATE INDEX user_notifications_inbox_idx ON user_notifications(user_id, created_at DESC, id);
