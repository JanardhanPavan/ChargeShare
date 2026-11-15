CREATE TABLE listing_review_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id UUID NOT NULL REFERENCES charger_listings(id),
    reviewer_user_id UUID NOT NULL REFERENCES app_users(id),
    decision VARCHAR(20) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
    previous_verification_status VARCHAR(20) NOT NULL,
    resulting_verification_status VARCHAR(20) NOT NULL,
    review_note TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (length(trim(review_note)) > 0)
);

CREATE INDEX listing_review_events_listing_idx ON listing_review_events(listing_id, created_at DESC);
CREATE INDEX listing_review_events_reviewer_idx ON listing_review_events(reviewer_user_id, created_at DESC);
