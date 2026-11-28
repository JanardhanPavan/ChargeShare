CREATE TABLE vehicle_manufacturers (
    id UUID PRIMARY KEY,
    slug VARCHAR(100) NOT NULL UNIQUE,
    display_name VARCHAR(200) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE vehicle_models (id UUID PRIMARY KEY, manufacturer_id UUID, display_name VARCHAR(200), category VARCHAR(30), active BOOLEAN);
CREATE TABLE vehicle_variants (id UUID PRIMARY KEY, model_id UUID, display_name VARCHAR(200), active BOOLEAN);
CREATE TABLE vehicle_model_years (
    id UUID PRIMARY KEY, variant_id UUID, model_year SMALLINT, catalogue_status VARCHAR(20), source_id UUID
);
CREATE TABLE charger_models (id UUID PRIMARY KEY, catalogue_status VARCHAR(20), source_id UUID);
CREATE TABLE catalogue_sources (id UUID PRIMARY KEY, source_name VARCHAR(200), source_uri VARCHAR(1000));
CREATE TABLE vehicle_specifications (id UUID PRIMARY KEY, vehicle_model_year_id UUID, source_id UUID);
CREATE TABLE charger_specifications (id UUID PRIMARY KEY, charger_model_id UUID, source_id UUID);
CREATE TABLE compatibility_rule_sources (compatibility_rule_id UUID, source_id UUID, evidence_role VARCHAR(30));
CREATE TABLE compatibility_rules (
    id UUID PRIMARY KEY,
    vehicle_model_year_id UUID,
    charger_model_id UUID,
    outcome VARCHAR(20),
    verification_status VARCHAR(20),
    revision INTEGER,
    reviewed_at TIMESTAMP WITH TIME ZONE,
    source_id UUID,
    effective_from TIMESTAMP WITH TIME ZONE,
    effective_until TIMESTAMP WITH TIME ZONE
);
CREATE TABLE vehicle_model_year_connectors (
    vehicle_model_year_id UUID, connector_type_id UUID, verification_status VARCHAR(20), source_id UUID
);
CREATE TABLE charger_model_connectors (
    charger_model_id UUID, connector_type_id UUID, verification_status VARCHAR(20), source_id UUID
);
CREATE TABLE connector_types (id UUID PRIMARY KEY, verification_status VARCHAR(20));
CREATE TABLE connector_standard_support (
    connector_type_id UUID, charging_standard_id UUID, verification_status VARCHAR(20), source_id UUID
);
CREATE TABLE vehicle_model_year_standards (
    vehicle_model_year_id UUID, charging_standard_id UUID, verification_status VARCHAR(20), source_id UUID
);
CREATE TABLE charger_model_standards (
    charger_model_id UUID, charging_standard_id UUID, verification_status VARCHAR(20), source_id UUID
);
CREATE TABLE charging_standards (id UUID PRIMARY KEY, verification_status VARCHAR(20));
CREATE TABLE app_users (
    id UUID PRIMARY KEY, phone_e164 VARCHAR(16) UNIQUE, display_name VARCHAR(120),
    phone_verified_at TIMESTAMP WITH TIME ZONE, created_at TIMESTAMP WITH TIME ZONE DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT now(), deleted_at TIMESTAMP WITH TIME ZONE
);
CREATE TABLE user_roles (user_id UUID, role VARCHAR(20), granted_at TIMESTAMP WITH TIME ZONE DEFAULT now(), PRIMARY KEY (user_id, role));
CREATE TABLE otp_challenges (
    id UUID PRIMARY KEY, phone_e164 VARCHAR(16), code_hash VARCHAR(100), created_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE, consumed_at TIMESTAMP WITH TIME ZONE,
    attempts SMALLINT DEFAULT 0
);
CREATE TABLE user_sessions (
    id UUID PRIMARY KEY, user_id UUID, token_hash CHAR(64) UNIQUE, created_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE, revoked_at TIMESTAMP WITH TIME ZONE
);
CREATE TABLE user_refresh_tokens (
    id UUID PRIMARY KEY, session_id UUID, token_hash CHAR(64) UNIQUE, created_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE, used_at TIMESTAMP WITH TIME ZONE, revoked_at TIMESTAMP WITH TIME ZONE,
    replaced_by_id UUID, CHECK (expires_at > created_at), CHECK (replaced_by_id IS NULL OR used_at IS NOT NULL)
);
CREATE TABLE user_vehicles (
    id UUID PRIMARY KEY, user_id UUID, vehicle_model_year_id UUID, label VARCHAR(80),
    manual_manufacturer VARCHAR(120), manual_model VARCHAR(120), manual_category VARCHAR(30),
    manual_charger_connector_type VARCHAR(80), manual_max_ac_kw NUMERIC(7, 2), manual_max_dc_kw NUMERIC(7, 2),
    manual_charging_notes VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT now(), UNIQUE (user_id, vehicle_model_year_id, label)
);
CREATE TABLE charger_listings (
    id UUID PRIMARY KEY, owner_user_id UUID NOT NULL, charger_model_id UUID,
    manual_charger_description VARCHAR(300), title VARCHAR(120) NOT NULL,
    physical_charger_confirmed BOOLEAN NOT NULL, safety_requirements_acknowledged BOOLEAN NOT NULL,
    exact_latitude DOUBLE PRECISION NOT NULL, exact_longitude DOUBLE PRECISION NOT NULL,
    approximate_latitude DOUBLE PRECISION NOT NULL, approximate_longitude DOUBLE PRECISION NOT NULL,
    address_private TEXT NOT NULL, price_per_hour_paise BIGINT NOT NULL,
    verification_status VARCHAR(20) NOT NULL, listing_status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT now(), updated_at TIMESTAMP WITH TIME ZONE DEFAULT now()
);
