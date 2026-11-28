package in.chargeshare.api.listing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/listings")
public class PublicListingController {
	private final JdbcTemplate jdbc;

	public PublicListingController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	@GetMapping("/{listingId}")
	public ListingDetails details(@PathVariable UUID listingId) {
		List<ListingHeader> rows = jdbc.query("""
				SELECT l.id, l.title, l.verification_status, l.listing_status, l.price_per_hour_paise, l.created_at,
				       l.approximate_latitude, l.approximate_longitude, l.charger_model_id,
				       l.manual_charger_description, cm.display_name AS manufacturer_name,
				       m.display_name AS model_name, m.hardware_revision, m.catalogue_status AS model_status
				FROM charger_listings l
			LEFT JOIN charger_models m ON m.id = l.charger_model_id
			LEFT JOIN charger_manufacturers cm ON cm.id = m.manufacturer_id
			WHERE l.id = ? AND l.verification_status = 'VERIFIED' AND l.listing_status = 'ACTIVE'
			""", (rs, row) -> new ListingHeader(rs.getObject("id", UUID.class), rs.getString("title"),
				rs.getString("verification_status"), rs.getString("listing_status"), rs.getLong("price_per_hour_paise"),
				rs.getTimestamp("created_at").toInstant(),
				rs.getDouble("approximate_latitude"), rs.getDouble("approximate_longitude"),
				rs.getObject("charger_model_id", UUID.class), rs.getString("manual_charger_description"),
				rs.getString("manufacturer_name"), rs.getString("model_name"), rs.getString("hardware_revision"), rs.getString("model_status")), listingId);
		if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Charger listing not found");
		ListingHeader listing = rows.getFirst();
		List<Availability> availability = jdbc.query("""
				SELECT id, start_at, end_at, minimum_duration_minutes, maximum_duration_minutes, duration_step_minutes
				FROM charger_availability WHERE listing_id = ? AND end_at > now() ORDER BY start_at, id
				""", (rs, row) -> new Availability(rs.getObject("id", UUID.class), rs.getTimestamp("start_at").toInstant(),
				rs.getTimestamp("end_at").toInstant(), rs.getInt("minimum_duration_minutes"),
				rs.getInt("maximum_duration_minutes"), rs.getInt("duration_step_minutes")), listingId);
		List<Connector> connectors = listing.chargerModelId() == null ? List.of() : jdbc.query("""
				SELECT c.id, c.display_name, cmc.verification_status FROM charger_model_connectors cmc
				JOIN connector_types c ON c.id = cmc.connector_type_id
				WHERE cmc.charger_model_id = ? AND cmc.verification_status <> 'DEPRECATED' ORDER BY c.display_name, c.id
				""", (rs, row) -> new Connector(rs.getObject("id", UUID.class), rs.getString("display_name"),
				rs.getString("verification_status")), listing.chargerModelId());
		List<ChargingStandard> standards = listing.chargerModelId() == null ? List.of() : jdbc.query("""
				SELECT s.id, s.display_name, cms.verification_status FROM charger_model_standards cms
				JOIN charging_standards s ON s.id = cms.charging_standard_id
				WHERE cms.charger_model_id = ? AND cms.verification_status <> 'DEPRECATED' ORDER BY s.display_name, s.id
				""", (rs, row) -> new ChargingStandard(rs.getObject("id", UUID.class), rs.getString("display_name"),
				rs.getString("verification_status")), listing.chargerModelId());
		List<Specification> specifications = listing.chargerModelId() == null ? List.of() : jdbc.query("""
				SELECT s.specification_key, s.value_text, s.value_numeric, s.unit, s.verification_status
				FROM charger_specifications s WHERE s.charger_model_id = ? AND s.verification_status <> 'DEPRECATED'
			ORDER BY s.specification_key, s.revision DESC, s.id
			""", (rs, row) -> new Specification(rs.getString("specification_key"), rs.getString("value_text"),
				rs.getBigDecimal("value_numeric"), rs.getString("unit"), rs.getString("verification_status")), listing.chargerModelId());
		return new ListingDetails(listing.id(), listing.title(), listing.verificationStatus(), listing.listingStatus(),
			listing.pricePerHourPaise(), listing.createdAt(), listing.approximateLatitude(), listing.approximateLongitude(), listing.chargerModelId(),
			listing.manualChargerDescription(), listing.manufacturerName(), listing.modelName(), listing.hardwareRevision(),
			listing.modelStatus(), connectors, standards, specifications, availability);
	}

	private record ListingHeader(UUID id, String title, String verificationStatus, String listingStatus,
		long pricePerHourPaise, Instant createdAt, double approximateLatitude, double approximateLongitude, UUID chargerModelId,
		String manualChargerDescription, String manufacturerName, String modelName, String hardwareRevision, String modelStatus) {}
	public record Connector(UUID id, String displayName, String verificationStatus) {}
	public record ChargingStandard(UUID id, String displayName, String verificationStatus) {}
	public record Specification(String key, String textValue, BigDecimal numericValue, String unit, String verificationStatus) {}
	public record Availability(UUID id, Instant startAt, Instant endAt, int minimumDurationMinutes,
		int maximumDurationMinutes, int durationStepMinutes) {}
	public record ListingDetails(UUID id, String title, String verificationStatus, String listingStatus,
		long pricePerHourPaise, Instant createdAt, double approximateLatitude, double approximateLongitude, UUID chargerModelId,
		String manualChargerDescription, String manufacturerName, String chargerModelName, String hardwareRevision,
		String chargerCatalogueStatus, List<Connector> connectors, List<ChargingStandard> chargingStandards,
		List<Specification> specifications, List<Availability> availability) {}
}
