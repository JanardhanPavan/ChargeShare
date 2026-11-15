CREATE TABLE support_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID REFERENCES bookings(id),
    opened_by_user_id UUID NOT NULL REFERENCES app_users(id),
    subject VARCHAR(160) NOT NULL,
    category VARCHAR(30) NOT NULL CHECK (category IN ('BOOKING', 'CHARGER_ACCESS', 'SAFETY', 'PAYMENT', 'OTHER')),
    status VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'CLOSED')),
    assigned_to_user_id UUID REFERENCES app_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ,
    CHECK (length(trim(subject)) > 0)
);

CREATE INDEX support_tickets_queue_idx ON support_tickets(status, created_at) WHERE status IN ('OPEN', 'IN_REVIEW');
CREATE INDEX support_tickets_opener_idx ON support_tickets(opened_by_user_id, created_at DESC);
CREATE INDEX support_tickets_booking_idx ON support_tickets(booking_id, created_at DESC) WHERE booking_id IS NOT NULL;

CREATE TABLE support_ticket_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES support_tickets(id),
    author_user_id UUID REFERENCES app_users(id),
    author_role VARCHAR(20) NOT NULL CHECK (author_role IN ('DRIVER', 'OWNER', 'SUPPORT', 'ADMIN')),
    message TEXT NOT NULL CHECK (length(trim(message)) BETWEEN 1 AND 5000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX support_ticket_messages_ticket_idx ON support_ticket_messages(ticket_id, created_at, id);

CREATE TABLE support_ticket_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES support_tickets(id),
    actor_user_id UUID REFERENCES app_users(id),
    actor_role VARCHAR(20) NOT NULL CHECK (actor_role IN ('DRIVER', 'OWNER', 'SUPPORT', 'ADMIN', 'SYSTEM')),
    from_status VARCHAR(20),
    to_status VARCHAR(20) NOT NULL CHECK (to_status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'CLOSED')),
    note VARCHAR(1000) NOT NULL CHECK (length(trim(note)) > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX support_ticket_events_ticket_idx ON support_ticket_events(ticket_id, created_at, id);
