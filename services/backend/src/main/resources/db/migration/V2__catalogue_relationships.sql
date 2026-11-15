CREATE TABLE connector_standard_support (
    connector_type_id UUID NOT NULL REFERENCES connector_types(id),
    charging_standard_id UUID NOT NULL REFERENCES charging_standards(id),
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL),
    PRIMARY KEY (connector_type_id, charging_standard_id)
);
