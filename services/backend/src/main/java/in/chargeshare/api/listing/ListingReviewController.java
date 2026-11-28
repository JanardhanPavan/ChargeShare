package in.chargeshare.api.listing;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/v1/admin/listings")
public class ListingReviewController {
	private final JdbcTemplate jdbc;

	public ListingReviewController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	@GetMapping("/review-queue")
	public List<ReviewQueueItem> queue(@AuthenticationPrincipal ChargeSharePrincipal admin) {
		requireAdmin(admin);
		return jdbc.query("""
				SELECT l.id, l.owner_user_id, l.charger_model_id, l.manual_charger_description, l.title,
				       physical_charger_confirmed, safety_requirements_acknowledged,
				       approximate_latitude, approximate_longitude, price_per_hour_paise, l.created_at,
				       cm.display_name AS manufacturer_name, m.display_name AS model_name, m.hardware_revision
				FROM charger_listings l
				LEFT JOIN charger_models m ON m.id = l.charger_model_id
				LEFT JOIN charger_manufacturers cm ON cm.id = m.manufacturer_id
				WHERE l.verification_status = 'PENDING_REVIEW'
				ORDER BY l.created_at, l.id LIMIT 100
				""", (rs, row) -> new ReviewQueueItem(rs.getObject("id", UUID.class),
				rs.getObject("owner_user_id", UUID.class), rs.getObject("charger_model_id", UUID.class),
				rs.getString("manual_charger_description"), rs.getString("title"),
				rs.getBoolean("physical_charger_confirmed"), rs.getBoolean("safety_requirements_acknowledged"),
				rs.getDouble("approximate_latitude"), rs.getDouble("approximate_longitude"),
				rs.getLong("price_per_hour_paise"), rs.getTimestamp("created_at").toInstant(),
				rs.getString("manufacturer_name"), rs.getString("model_name"), rs.getString("hardware_revision")));
	}

	@PostMapping("/{listingId}/review")
	@Transactional
	public ReviewDecisionResponse review(@AuthenticationPrincipal ChargeSharePrincipal admin,
			@PathVariable UUID listingId, @Valid @RequestBody ReviewDecisionRequest request) {
		requireAdmin(admin);
		String decision = request.decision().toUpperCase(java.util.Locale.ROOT);
		String resultingStatus = switch (decision) {
			case "APPROVE" -> "VERIFIED";
			case "REJECT" -> "REJECTED";
			default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision must be APPROVE or REJECT");
		};
		var current = jdbc.query("SELECT verification_status FROM charger_listings WHERE id = ? FOR UPDATE",
				(rs, row) -> rs.getString("verification_status"), listingId);
		if (current.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
		String previousStatus = current.getFirst();
		if (!"PENDING_REVIEW".equals(previousStatus)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending listings can be reviewed");
		}
		jdbc.update("UPDATE charger_listings SET verification_status = ?, listing_status = 'PAUSED', updated_at = now() WHERE id = ?",
				resultingStatus, listingId);
		UUID eventId = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO listing_review_events (id, listing_id, reviewer_user_id, decision,
				 previous_verification_status, resulting_verification_status, review_note)
				VALUES (?, ?, ?, ?, ?, ?, ?)
				""", eventId, listingId, admin.userId(), "APPROVE".equals(decision) ? "APPROVED" : "REJECTED",
				previousStatus, resultingStatus, request.reviewNote().trim());
		return new ReviewDecisionResponse(eventId, listingId, resultingStatus, "PAUSED", Instant.now());
	}

	private static void requireAdmin(ChargeSharePrincipal principal) {
		if (principal == null || principal.roles() == null || !principal.roles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator role required");
		}
	}

	public record ReviewDecisionRequest(@NotBlank @Pattern(regexp = "(?i)APPROVE|REJECT") String decision,
			@NotBlank @Size(max = 2000) String reviewNote) {}
	public record ReviewQueueItem(UUID id, UUID ownerUserId, UUID chargerModelId, String manualChargerDescription,
			String title, boolean physicalChargerConfirmed, boolean safetyRequirementsAcknowledged,
		double approximateLatitude, double approximateLongitude, long pricePerHourPaise, Instant createdAt,
		String manufacturerName, String chargerModelName, String hardwareRevision) {}
	public record ReviewDecisionResponse(UUID reviewEventId, UUID listingId, String verificationStatus,
			String listingStatus, Instant reviewedAt) {}
}
