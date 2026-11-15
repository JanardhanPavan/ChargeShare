INSERT INTO vehicle_manufacturers (id, slug, display_name, active)
VALUES ('00000000-0000-0000-0000-000000000001', 'test-motor-works', 'Test Motor Works', TRUE);
INSERT INTO vehicle_models (id, manufacturer_id, display_name, active)
VALUES ('00000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000001', 'Test EV', TRUE);
INSERT INTO vehicle_variants (id, model_id, display_name, active)
VALUES ('00000000-0000-0000-0000-000000000021', '00000000-0000-0000-0000-000000000011', 'Long Range', TRUE);
INSERT INTO vehicle_model_years (id, variant_id, model_year, catalogue_status)
VALUES ('00000000-0000-0000-0000-000000000101', '00000000-0000-0000-0000-000000000021', 2024, 'VERIFIED');
INSERT INTO charger_models (id, catalogue_status)
VALUES ('00000000-0000-0000-0000-000000000201', 'VERIFIED');
