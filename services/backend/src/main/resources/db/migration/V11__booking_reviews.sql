CREATE TABLE booking_reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL UNIQUE REFERENCES bookings(id),
    listing_id UUID NOT NULL REFERENCES charger_listings(id),
    reviewer_user_id UUID NOT NULL REFERENCES app_users(id),
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (comment IS NULL OR length(trim(comment)) > 0)
);

CREATE INDEX booking_reviews_listing_idx ON booking_reviews(listing_id, created_at DESC);
