CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE catalogue_sources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_name VARCHAR(200) NOT NULL,
    source_uri TEXT NOT NULL,
    source_type VARCHAR(30) NOT NULL CHECK (source_type IN ('MANUFACTURER', 'STANDARD_BODY', 'OTHER')),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (source_uri)
);

CREATE TABLE vehicle_manufacturers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug VARCHAR(100) NOT NULL UNIQUE,
    display_name VARCHAR(200) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE vehicle_models (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    manufacturer_id UUID NOT NULL REFERENCES vehicle_manufacturers(id),
    slug VARCHAR(120) NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    category VARCHAR(30) NOT NULL CHECK (category IN ('TWO_WHEELER', 'THREE_WHEELER', 'FOUR_WHEELER')),
    source_id UUID REFERENCES catalogue_sources(id),
    reviewed_at TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT true,
    UNIQUE (manufacturer_id, slug)
);

CREATE TABLE vehicle_variants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model_id UUID NOT NULL REFERENCES vehicle_models(id),
    slug VARCHAR(120) NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    source_id UUID REFERENCES catalogue_sources(id),
    reviewed_at TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT true,
    UNIQUE (model_id, slug)
);

CREATE TABLE vehicle_model_years (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    variant_id UUID NOT NULL REFERENCES vehicle_variants(id),
    model_year SMALLINT NOT NULL CHECK (model_year BETWEEN 1886 AND 2200),
    source_id UUID REFERENCES catalogue_sources(id),
    reviewed_at TIMESTAMPTZ,
    catalogue_status VARCHAR(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (catalogue_status IN ('UNVERIFIED', 'UNDER_REVIEW', 'VERIFIED', 'DEPRECATED')),
    CHECK (catalogue_status <> 'VERIFIED' OR source_id IS NOT NULL),
    UNIQUE (variant_id, model_year)
);

CREATE TABLE vehicle_specifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_model_year_id UUID NOT NULL REFERENCES vehicle_model_years(id),
    specification_key VARCHAR(100) NOT NULL,
    value_text TEXT,
    value_numeric NUMERIC(14, 4),
    unit VARCHAR(40),
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    reviewed_at TIMESTAMPTZ,
    revision INTEGER NOT NULL DEFAULT 1 CHECK (revision > 0),
    CHECK (verification_status <> 'VERIFIED' OR
        (source_id IS NOT NULL AND (value_text IS NOT NULL OR value_numeric IS NOT NULL))),
    UNIQUE (vehicle_model_year_id, specification_key, revision)
);

CREATE TABLE charger_manufacturers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug VARCHAR(100) NOT NULL UNIQUE,
    display_name VARCHAR(200) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE charger_models (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    manufacturer_id UUID NOT NULL REFERENCES charger_manufacturers(id),
    slug VARCHAR(120) NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    hardware_revision VARCHAR(100),
    source_id UUID REFERENCES catalogue_sources(id),
    reviewed_at TIMESTAMPTZ,
    catalogue_status VARCHAR(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (catalogue_status IN ('UNVERIFIED', 'UNDER_REVIEW', 'VERIFIED', 'DEPRECATED')),
    CHECK (catalogue_status <> 'VERIFIED' OR source_id IS NOT NULL),
    UNIQUE (manufacturer_id, slug, hardware_revision)
);

CREATE TABLE connector_types (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug VARCHAR(80) NOT NULL UNIQUE,
    display_name VARCHAR(160) NOT NULL,
    source_id UUID REFERENCES catalogue_sources(id),
    reviewed_at TIMESTAMPTZ,
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL)
);

CREATE TABLE charging_standards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug VARCHAR(80) NOT NULL UNIQUE,
    display_name VARCHAR(160) NOT NULL,
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DEPRECATED')),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL)
);

CREATE TABLE vehicle_model_year_connectors (
    vehicle_model_year_id UUID NOT NULL REFERENCES vehicle_model_years(id),
    connector_type_id UUID NOT NULL REFERENCES connector_types(id),
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL),
    PRIMARY KEY (vehicle_model_year_id, connector_type_id)
);

CREATE TABLE vehicle_model_year_standards (
    vehicle_model_year_id UUID NOT NULL REFERENCES vehicle_model_years(id),
    charging_standard_id UUID NOT NULL REFERENCES charging_standards(id),
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL),
    PRIMARY KEY (vehicle_model_year_id, charging_standard_id)
);

CREATE TABLE charger_specifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    charger_model_id UUID NOT NULL REFERENCES charger_models(id),
    specification_key VARCHAR(100) NOT NULL,
    value_text TEXT,
    value_numeric NUMERIC(14, 4),
    unit VARCHAR(40),
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    reviewed_at TIMESTAMPTZ,
    revision INTEGER NOT NULL DEFAULT 1 CHECK (revision > 0),
    CHECK (verification_status <> 'VERIFIED' OR
        (source_id IS NOT NULL AND (value_text IS NOT NULL OR value_numeric IS NOT NULL))),
    UNIQUE (charger_model_id, specification_key, revision)
);

CREATE TABLE charger_model_connectors (
    charger_model_id UUID NOT NULL REFERENCES charger_models(id),
    connector_type_id UUID NOT NULL REFERENCES connector_types(id),
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL),
    PRIMARY KEY (charger_model_id, connector_type_id)
);

CREATE TABLE compatibility_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_model_year_id UUID NOT NULL REFERENCES vehicle_model_years(id),
    charger_model_id UUID NOT NULL REFERENCES charger_models(id),
    outcome VARCHAR(20) NOT NULL CHECK (outcome IN ('COMPATIBLE', 'INCOMPATIBLE', 'UNKNOWN')),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    source_id UUID REFERENCES catalogue_sources(id),
    effective_from TIMESTAMPTZ NOT NULL DEFAULT now(),
    effective_until TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    revision INTEGER NOT NULL DEFAULT 1 CHECK (revision > 0),
    CHECK (effective_until IS NULL OR effective_until > effective_from),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL),
    UNIQUE (vehicle_model_year_id, charger_model_id, revision)
);

CREATE INDEX vehicle_models_manufacturer_idx ON vehicle_models(manufacturer_id, active);
CREATE INDEX vehicle_variants_model_idx ON vehicle_variants(model_id, active);
CREATE INDEX charger_models_manufacturer_idx ON charger_models(manufacturer_id, catalogue_status);
CREATE INDEX compatibility_lookup_idx ON compatibility_rules(vehicle_model_year_id, charger_model_id, effective_until);
