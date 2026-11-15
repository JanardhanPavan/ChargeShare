CREATE TABLE compatibility_rule_sources (
    compatibility_rule_id UUID NOT NULL REFERENCES compatibility_rules(id),
    source_id UUID NOT NULL REFERENCES catalogue_sources(id),
    evidence_role VARCHAR(30) NOT NULL CHECK (evidence_role IN ('VEHICLE', 'CHARGER', 'STANDARD')),
    evidence_notes TEXT NOT NULL,
    PRIMARY KEY (compatibility_rule_id, source_id, evidence_role)
);

COMMENT ON TABLE compatibility_rule_sources IS
    'Multiple source records supporting a compatibility rule; compatibility_rules.source_id remains the primary source for API compatibility.';

DO $$
DECLARE
    mg_source UUID;
    statiq_source UUID;
    iec_source UUID;
    mg_manufacturer UUID;
    mg_model UUID;
    mg_variant UUID;
    mg_year UUID;
    statiq_manufacturer UUID;
    statiq_charger UUID;
    type2_connector UUID;
    iec_ac_standard UUID;
    rule_id UUID;
BEGIN
    INSERT INTO catalogue_sources (source_name, source_uri, source_type)
    VALUES ('JSW MG Motor India — Comet EV 2024 brochure',
            'https://dealers.mgmotor.co.in/files/banner_images/349472/7446_1734166394_Comet.pdf', 'MANUFACTURER')
    ON CONFLICT (source_uri) DO UPDATE SET source_name = EXCLUDED.source_name
    RETURNING id INTO mg_source;

    INSERT INTO catalogue_sources (source_name, source_uri, source_type)
    VALUES ('Statiq — 3.3 kW Portable EV Charger product specifications',
            'https://www.statiq.in/3.3kw', 'MANUFACTURER')
    ON CONFLICT (source_uri) DO UPDATE SET source_name = EXCLUDED.source_name
    RETURNING id INTO statiq_source;

    INSERT INTO catalogue_sources (source_name, source_uri, source_type)
    VALUES ('IEC 62196-2:2025 — AC EV connector dimensional compatibility',
            'https://webstore.iec.ch/en/publication/86317', 'STANDARD_BODY')
    ON CONFLICT (source_uri) DO UPDATE SET source_name = EXCLUDED.source_name
    RETURNING id INTO iec_source;

    INSERT INTO vehicle_manufacturers (slug, display_name)
    VALUES ('mg-motor-india', 'JSW MG Motor India')
    ON CONFLICT (slug) DO UPDATE SET display_name = EXCLUDED.display_name, active = true
    RETURNING id INTO mg_manufacturer;

    INSERT INTO vehicle_models (manufacturer_id, slug, display_name, category, source_id, reviewed_at, active)
    VALUES (mg_manufacturer, 'comet-ev', 'Comet EV', 'FOUR_WHEELER', mg_source, now(), true)
    ON CONFLICT (manufacturer_id, slug) DO UPDATE
        SET display_name = EXCLUDED.display_name, category = EXCLUDED.category,
            source_id = EXCLUDED.source_id, reviewed_at = EXCLUDED.reviewed_at, active = true
    RETURNING id INTO mg_model;

    INSERT INTO vehicle_variants (model_id, slug, display_name, source_id, reviewed_at, active)
    VALUES (mg_model, 'executive', 'Executive', mg_source, now(), true)
    ON CONFLICT (model_id, slug) DO UPDATE
        SET display_name = EXCLUDED.display_name, source_id = EXCLUDED.source_id,
            reviewed_at = EXCLUDED.reviewed_at, active = true
    RETURNING id INTO mg_variant;

    INSERT INTO vehicle_model_years (variant_id, model_year, source_id, reviewed_at, catalogue_status)
    VALUES (mg_variant, 2024, mg_source, now(), 'VERIFIED')
    ON CONFLICT (variant_id, model_year) DO UPDATE
        SET source_id = EXCLUDED.source_id, reviewed_at = EXCLUDED.reviewed_at, catalogue_status = 'VERIFIED'
    RETURNING id INTO mg_year;

    INSERT INTO vehicle_specifications
        (vehicle_model_year_id, specification_key, value_numeric, unit, source_id, verification_status, reviewed_at)
    VALUES (mg_year, 'battery_capacity', 17.3, 'kWh', mg_source, 'VERIFIED', now()),
           (mg_year, 'reference_ac_charger_power', 3.3, 'kW', mg_source, 'VERIFIED', now())
    ON CONFLICT (vehicle_model_year_id, specification_key, revision) DO UPDATE
        SET value_numeric = EXCLUDED.value_numeric, unit = EXCLUDED.unit,
            source_id = EXCLUDED.source_id, verification_status = 'VERIFIED', reviewed_at = EXCLUDED.reviewed_at;

    INSERT INTO charger_manufacturers (slug, display_name)
    VALUES ('statiq', 'Statiq')
    ON CONFLICT (slug) DO UPDATE SET display_name = EXCLUDED.display_name, active = true
    RETURNING id INTO statiq_manufacturer;

    INSERT INTO charger_models
        (manufacturer_id, slug, display_name, hardware_revision, source_id, reviewed_at, catalogue_status)
    VALUES (statiq_manufacturer, 'portable-ev-charger-3-3kw', '3.3 kW Portable EV Charger', '3.3 kW', statiq_source, now(), 'VERIFIED')
    ON CONFLICT (manufacturer_id, slug, hardware_revision) DO UPDATE
        SET display_name = EXCLUDED.display_name, source_id = EXCLUDED.source_id,
            reviewed_at = EXCLUDED.reviewed_at, catalogue_status = 'VERIFIED'
    RETURNING id INTO statiq_charger;

    INSERT INTO charger_specifications
        (charger_model_id, specification_key, value_numeric, unit, source_id, verification_status, reviewed_at)
    VALUES (statiq_charger, 'maximum_output_power', 3.3, 'kW', statiq_source, 'VERIFIED', now()),
           (statiq_charger, 'input_voltage_nominal', 230, 'V AC', statiq_source, 'VERIFIED', now())
    ON CONFLICT (charger_model_id, specification_key, revision) DO UPDATE
        SET value_numeric = EXCLUDED.value_numeric, unit = EXCLUDED.unit,
            source_id = EXCLUDED.source_id, verification_status = 'VERIFIED', reviewed_at = EXCLUDED.reviewed_at;

    INSERT INTO connector_types (slug, display_name, source_id, reviewed_at, verification_status)
    VALUES ('type-2', 'Type 2 AC', iec_source, now(), 'VERIFIED')
    ON CONFLICT (slug) DO UPDATE
        SET display_name = EXCLUDED.display_name, source_id = EXCLUDED.source_id,
            reviewed_at = EXCLUDED.reviewed_at, verification_status = 'VERIFIED'
    RETURNING id INTO type2_connector;

    INSERT INTO charging_standards (slug, display_name, source_id, verification_status)
    VALUES ('iec-62196-2-ac', 'IEC 62196-2 AC', iec_source, 'VERIFIED')
    ON CONFLICT (slug) DO UPDATE
        SET display_name = EXCLUDED.display_name, source_id = EXCLUDED.source_id, verification_status = 'VERIFIED'
    RETURNING id INTO iec_ac_standard;

    INSERT INTO connector_standard_support (connector_type_id, charging_standard_id, source_id, verification_status)
    VALUES (type2_connector, iec_ac_standard, iec_source, 'VERIFIED')
    ON CONFLICT (connector_type_id, charging_standard_id) DO UPDATE
        SET source_id = EXCLUDED.source_id, verification_status = 'VERIFIED';

    INSERT INTO vehicle_model_year_connectors (vehicle_model_year_id, connector_type_id, source_id, verification_status)
    VALUES (mg_year, type2_connector, mg_source, 'VERIFIED')
    ON CONFLICT (vehicle_model_year_id, connector_type_id) DO UPDATE
        SET source_id = EXCLUDED.source_id, verification_status = 'VERIFIED';

    INSERT INTO vehicle_model_year_standards (vehicle_model_year_id, charging_standard_id, source_id, verification_status)
    VALUES (mg_year, iec_ac_standard, iec_source, 'VERIFIED')
    ON CONFLICT (vehicle_model_year_id, charging_standard_id) DO UPDATE
        SET source_id = EXCLUDED.source_id, verification_status = 'VERIFIED';

    INSERT INTO charger_model_connectors (charger_model_id, connector_type_id, source_id, verification_status)
    VALUES (statiq_charger, type2_connector, statiq_source, 'VERIFIED')
    ON CONFLICT (charger_model_id, connector_type_id) DO UPDATE
        SET source_id = EXCLUDED.source_id, verification_status = 'VERIFIED';

    INSERT INTO charger_model_standards (charger_model_id, charging_standard_id, source_id, verification_status)
    VALUES (statiq_charger, iec_ac_standard, iec_source, 'VERIFIED')
    ON CONFLICT (charger_model_id, charging_standard_id) DO UPDATE
        SET source_id = EXCLUDED.source_id, verification_status = 'VERIFIED';

    INSERT INTO compatibility_rules
        (vehicle_model_year_id, charger_model_id, outcome, verification_status, source_id, reviewed_at, revision)
    VALUES (mg_year, statiq_charger, 'COMPATIBLE', 'VERIFIED', iec_source, now(), 1)
    ON CONFLICT (vehicle_model_year_id, charger_model_id, revision) DO UPDATE
        SET outcome = EXCLUDED.outcome, verification_status = 'VERIFIED', source_id = EXCLUDED.source_id,
            reviewed_at = EXCLUDED.reviewed_at, effective_from = now(), effective_until = NULL
    RETURNING id INTO rule_id;

    INSERT INTO compatibility_rule_sources (compatibility_rule_id, source_id, evidence_role, evidence_notes)
    VALUES
        (rule_id, mg_source, 'VEHICLE', 'MG Comet EV 2024 brochure lists the Type 2 connection, 17.3 kWh battery, and 3.3 kW charging; 7.4 kW AC fast charging is reserved for FC variants.'),
        (rule_id, statiq_source, 'CHARGER', 'Statiq product specifications list a 3.3 kW AC portable charger with Type 2 AC output.'),
        (rule_id, iec_source, 'STANDARD', 'IEC 62196-2:2025 covers dimensional compatibility requirements for AC EV connectors and inlets.')
    ON CONFLICT (compatibility_rule_id, source_id, evidence_role) DO UPDATE
        SET evidence_notes = EXCLUDED.evidence_notes;
END $$;
