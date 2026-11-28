ALTER TABLE user_vehicles ALTER COLUMN vehicle_model_year_id DROP NOT NULL;

ALTER TABLE user_vehicles
    ADD COLUMN manual_manufacturer VARCHAR(120),
    ADD COLUMN manual_model VARCHAR(120),
    ADD COLUMN manual_category VARCHAR(30) CHECK (manual_category IN ('TWO_WHEELER', 'THREE_WHEELER', 'FOUR_WHEELER')),
    ADD COLUMN manual_charger_connector_type VARCHAR(80),
    ADD COLUMN manual_max_ac_kw NUMERIC(7, 2) CHECK (manual_max_ac_kw IS NULL OR manual_max_ac_kw BETWEEN 0.1 AND 250.0),
    ADD COLUMN manual_max_dc_kw NUMERIC(7, 2) CHECK (manual_max_dc_kw IS NULL OR manual_max_dc_kw BETWEEN 0.1 AND 500.0),
    ADD COLUMN manual_charging_notes VARCHAR(1000),
    ADD CONSTRAINT user_vehicles_catalogue_or_manual_check CHECK (
        (vehicle_model_year_id IS NOT NULL AND manual_manufacturer IS NULL AND manual_model IS NULL AND
         manual_category IS NULL AND manual_charger_connector_type IS NULL AND manual_max_ac_kw IS NULL AND
         manual_max_dc_kw IS NULL AND manual_charging_notes IS NULL)
        OR
        (vehicle_model_year_id IS NULL AND manual_manufacturer IS NOT NULL AND manual_model IS NOT NULL AND
         manual_category IS NOT NULL AND manual_charger_connector_type IS NOT NULL)
    );
