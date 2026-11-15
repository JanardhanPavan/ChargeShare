CREATE TABLE charger_model_standards (
    charger_model_id UUID NOT NULL REFERENCES charger_models(id),
    charging_standard_id UUID NOT NULL REFERENCES charging_standards(id),
    source_id UUID REFERENCES catalogue_sources(id),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (verification_status IN ('UNKNOWN', 'UNVERIFIED', 'VERIFIED', 'DISPUTED', 'DEPRECATED')),
    CHECK (verification_status <> 'VERIFIED' OR source_id IS NOT NULL),
    PRIMARY KEY (charger_model_id, charging_standard_id)
);

CREATE INDEX vehicle_year_status_idx ON vehicle_model_years(catalogue_status, variant_id);
CREATE INDEX compatibility_rule_active_idx ON compatibility_rules(
    vehicle_model_year_id, charger_model_id, effective_from, effective_until, revision DESC
);
