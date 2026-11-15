CREATE TABLE charger_listings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_user_id UUID NOT NULL REFERENCES app_users(id),
    charger_model_id UUID REFERENCES charger_models(id),
    manual_charger_description VARCHAR(300),
    title VARCHAR(120) NOT NULL,
    physical_charger_confirmed BOOLEAN NOT NULL DEFAULT false,
    safety_requirements_acknowledged BOOLEAN NOT NULL DEFAULT false,
    exact_latitude DOUBLE PRECISION NOT NULL CHECK (exact_latitude BETWEEN -90 AND 90),
    exact_longitude DOUBLE PRECISION NOT NULL CHECK (exact_longitude BETWEEN -180 AND 180),
    approximate_latitude DOUBLE PRECISION NOT NULL CHECK (approximate_latitude BETWEEN -90 AND 90),
    approximate_longitude DOUBLE PRECISION NOT NULL CHECK (approximate_longitude BETWEEN -180 AND 180),
    address_private TEXT NOT NULL,
    price_per_hour_paise BIGINT NOT NULL CHECK (price_per_hour_paise BETWEEN 0 AND 100000000),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING_REVIEW'
        CHECK (verification_status IN ('PENDING_REVIEW', 'VERIFIED', 'REJECTED')),
    listing_status VARCHAR(20) NOT NULL DEFAULT 'PAUSED'
        CHECK (listing_status IN ('PAUSED', 'ACTIVE', 'DEACTIVATED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (physical_charger_confirmed),
    CHECK (safety_requirements_acknowledged),
    CHECK (charger_model_id IS NOT NULL OR manual_charger_description IS NOT NULL),
    CHECK (verification_status = 'VERIFIED' OR listing_status <> 'ACTIVE')
);

CREATE INDEX charger_listings_owner_created_idx ON charger_listings(owner_user_id, created_at DESC);
CREATE INDEX charger_listings_public_geo_idx ON charger_listings USING GIST(
    (ST_SetSRID(ST_MakePoint(approximate_longitude, approximate_latitude), 4326)::geography))
    WHERE verification_status = 'VERIFIED' AND listing_status = 'ACTIVE';
