package in.chargeshare.api.compatibility;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CompatibilityRepository {
	private final JdbcTemplate jdbc;

	public CompatibilityRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<CompatibilityEvidence> findEvidence(UUID vehicleModelYearId, UUID chargerModelId) {
		List<CompatibilityEvidence> assets = jdbc.query("""
				SELECT v.catalogue_status AS vehicle_status, c.catalogue_status AS charger_status
				FROM vehicle_model_years v CROSS JOIN charger_models c
				WHERE v.id = ? AND c.id = ?
				""", (rs, row) -> new CompatibilityEvidence(
					rs.getString("vehicle_status"), rs.getString("charger_status"),
					null, false, null, false, false, null, null, null, null), vehicleModelYearId, chargerModelId);
		if (assets.isEmpty()) {
			return Optional.empty();
		}

		CompatibilityEvidence base = assets.getFirst();
		List<CompatibilityEvidence> rules = jdbc.query("""
				SELECT r.outcome, r.verification_status, r.revision, r.reviewed_at,
				       s.source_name, s.source_uri
				FROM compatibility_rules r
				LEFT JOIN catalogue_sources s ON s.id = r.source_id
				WHERE r.vehicle_model_year_id = ? AND r.charger_model_id = ?
				  AND r.effective_from <= now()
				  AND (r.effective_until IS NULL OR r.effective_until > now())
				ORDER BY r.revision DESC, r.effective_from DESC
				""", (rs, row) -> new CompatibilityEvidence(
					base.vehicleCatalogueStatus(), base.chargerCatalogueStatus(), rs.getString("outcome"),
					false, rs.getString("verification_status"), false, false, rs.getString("source_name"),
					rs.getString("source_uri"), instant(rs.getTimestamp("reviewed_at")), rs.getInt("revision")),
				vehicleModelYearId, chargerModelId);
		CompatibilityEvidence rule = rules.isEmpty() ? base : rules.getFirst();
		if (rules.size() > 1) {
			rule = new CompatibilityEvidence(rule.vehicleCatalogueStatus(), rule.chargerCatalogueStatus(),
				rule.ruleOutcome(), true, rule.ruleVerificationStatus(), false, false, rule.sourceName(),
				rule.sourceUri(), rule.reviewedAt(), rule.revision());
		}

		boolean verifiedInterface = exists("""
				SELECT EXISTS (
				  SELECT 1
				  FROM vehicle_model_year_connectors vc
				  JOIN charger_model_connectors cc ON cc.connector_type_id = vc.connector_type_id
				  JOIN connector_types ct ON ct.id = vc.connector_type_id
				  JOIN connector_standard_support css ON css.connector_type_id = ct.id
				  JOIN vehicle_model_year_standards vs ON vs.charging_standard_id = css.charging_standard_id
				  JOIN charger_model_standards cs ON cs.charging_standard_id = vs.charging_standard_id
				  JOIN charging_standards st ON st.id = vs.charging_standard_id
				  WHERE vc.vehicle_model_year_id = ? AND cc.charger_model_id = ?
				    AND vc.verification_status = 'VERIFIED' AND cc.verification_status = 'VERIFIED'
				    AND ct.verification_status = 'VERIFIED' AND css.verification_status = 'VERIFIED'
				    AND vs.verification_status = 'VERIFIED' AND cs.verification_status = 'VERIFIED'
				    AND st.verification_status = 'VERIFIED'
				)
				""", vehicleModelYearId, chargerModelId);

		return Optional.of(new CompatibilityEvidence(rule.vehicleCatalogueStatus(), rule.chargerCatalogueStatus(),
			rule.ruleOutcome(), rule.conflictingActiveRules(), rule.ruleVerificationStatus(), verifiedInterface, verifiedInterface,
			rule.sourceName(), rule.sourceUri(), rule.reviewedAt(), rule.revision()));
	}

	public List<CompatibilitySource> evidenceSources(UUID vehicleModelYearId, UUID chargerModelId) {
		return jdbc.query("""
				WITH request AS (
				  SELECT CAST(? AS UUID) AS vehicle_year_id, CAST(? AS UUID) AS charger_model_id
			), active_rules AS (
				  SELECT r.id, r.source_id
				  FROM compatibility_rules r CROSS JOIN request q
				  WHERE r.vehicle_model_year_id = q.vehicle_year_id
				    AND r.charger_model_id = q.charger_model_id
				    AND r.effective_from <= now()
				    AND (r.effective_until IS NULL OR r.effective_until > now())
			), source_ids AS (
				  SELECT v.source_id FROM vehicle_model_years v CROSS JOIN request q WHERE v.id = q.vehicle_year_id
				  UNION SELECT s.source_id FROM vehicle_specifications s CROSS JOIN request q WHERE s.vehicle_model_year_id = q.vehicle_year_id
				  UNION SELECT c.source_id FROM vehicle_model_year_connectors c CROSS JOIN request q WHERE c.vehicle_model_year_id = q.vehicle_year_id
				  UNION SELECT s.source_id FROM vehicle_model_year_standards s CROSS JOIN request q WHERE s.vehicle_model_year_id = q.vehicle_year_id
				  UNION SELECT m.source_id FROM charger_models m CROSS JOIN request q WHERE m.id = q.charger_model_id
				  UNION SELECT s.source_id FROM charger_specifications s CROSS JOIN request q WHERE s.charger_model_id = q.charger_model_id
				  UNION SELECT c.source_id FROM charger_model_connectors c CROSS JOIN request q WHERE c.charger_model_id = q.charger_model_id
				  UNION SELECT s.source_id FROM charger_model_standards s CROSS JOIN request q WHERE s.charger_model_id = q.charger_model_id
				  UNION SELECT source_id FROM active_rules
				  UNION SELECT rs.source_id FROM compatibility_rule_sources rs JOIN active_rules ar ON ar.id = rs.compatibility_rule_id
		)
			SELECT DISTINCT s.id, s.source_name, s.source_uri
			FROM source_ids i JOIN catalogue_sources s ON s.id = i.source_id
			ORDER BY s.source_name, s.source_uri
			""", (rs, row) -> new CompatibilitySource(rs.getObject("id", UUID.class),
					rs.getString("source_name"), rs.getString("source_uri")), vehicleModelYearId, chargerModelId);
	}

	private boolean exists(String sql, UUID vehicleModelYearId, UUID chargerModelId) {
		Boolean result = jdbc.queryForObject(sql, Boolean.class, vehicleModelYearId, chargerModelId);
		return Boolean.TRUE.equals(result);
	}

	private static java.time.Instant instant(Timestamp timestamp) {
		return timestamp == null ? null : timestamp.toInstant();
	}
}
