ALTER TABLE app_users ALTER COLUMN phone_e164 DROP NOT NULL;

ALTER TABLE charger_listings ALTER COLUMN exact_latitude DROP NOT NULL;
ALTER TABLE charger_listings ALTER COLUMN exact_longitude DROP NOT NULL;
ALTER TABLE charger_listings ALTER COLUMN approximate_latitude DROP NOT NULL;
ALTER TABLE charger_listings ALTER COLUMN approximate_longitude DROP NOT NULL;
ALTER TABLE charger_listings ALTER COLUMN address_private DROP NOT NULL;

ALTER TABLE booking_reviews ALTER COLUMN reviewer_user_id DROP NOT NULL;
ALTER TABLE support_tickets ALTER COLUMN opened_by_user_id DROP NOT NULL;

ALTER TABLE support_ticket_messages DROP CONSTRAINT support_ticket_messages_author_role_check;
ALTER TABLE support_ticket_messages ADD CONSTRAINT support_ticket_messages_author_role_check
    CHECK (author_role IN ('DRIVER', 'OWNER', 'SUPPORT', 'ADMIN', 'SYSTEM'));
