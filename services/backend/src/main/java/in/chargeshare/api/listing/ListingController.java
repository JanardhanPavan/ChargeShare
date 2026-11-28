package in.chargeshare.api.listing;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.config.JdbcTimes;
import in.chargeshare.api.listing.ListingDtos.CreateListingRequest;
import in.chargeshare.api.listing.ListingDtos.ListingResponse;
import in.chargeshare.api.listing.ListingDtos.AddAvailabilityRequest;
import in.chargeshare.api.listing.ListingDtos.AvailabilityResponse;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/v1/me/listings")
public class ListingController {
	private final JdbcTemplate jdbc;

	public ListingController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	@GetMapping
	public List<ListingResponse> mine(@AuthenticationPrincipal ChargeSharePrincipal user) {
		return jdbc.query("""
				SELECT id, charger_model_id, manual_charger_description, title, verification_status,
				       listing_status, price_per_hour_paise, approximate_latitude, approximate_longitude, created_at
				FROM charger_listings WHERE owner_user_id = ? ORDER BY created_at DESC, id
				""", (rs, row) -> new ListingResponse(rs.getObject("id", UUID.class),
				rs.getObject("charger_model_id", UUID.class), rs.getString("manual_charger_description"),
				rs.getString("title"), rs.getString("verification_status"), rs.getString("listing_status"),
				rs.getLong("price_per_hour_paise"), rs.getDouble("approximate_latitude"),
				rs.getDouble("approximate_longitude"), rs.getTimestamp("created_at").toInstant()), user.userId());
	}

	@GetMapping("/{id}")
	public OwnerListingDetails mineDetails(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id) {
		List<OwnerListingDetails> found = jdbc.query("""
				SELECT id, charger_model_id, manual_charger_description, title, verification_status, listing_status,
				       price_per_hour_paise, approximate_latitude, approximate_longitude, exact_latitude, exact_longitude,
				       address_private, created_at
				FROM charger_listings WHERE id = ? AND owner_user_id = ?
				""", (rs, row) -> new OwnerListingDetails(rs.getObject("id", UUID.class),
				rs.getObject("charger_model_id", UUID.class), rs.getString("manual_charger_description"),
				rs.getString("title"), rs.getString("verification_status"), rs.getString("listing_status"),
				rs.getLong("price_per_hour_paise"), rs.getDouble("approximate_latitude"), rs.getDouble("approximate_longitude"),
				rs.getObject("exact_latitude", Double.class), rs.getObject("exact_longitude", Double.class),
				rs.getString("address_private"), rs.getTimestamp("created_at").toInstant()), id, user.userId());
		if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
		return found.getFirst();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Transactional
	public ListingResponse create(@AuthenticationPrincipal ChargeSharePrincipal user,
			@Valid @RequestBody CreateListingRequest request) {
		requireActiveAccount(user.userId());
		if (!Boolean.TRUE.equals(request.physicalChargerConfirmed()) ||
				!Boolean.TRUE.equals(request.safetyRequirementsAcknowledged())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Confirm the physical charger and safety requirements before submitting");
		}
		String manual = normalize(request.manualChargerDescription());
		if (request.chargerModelId() == null && manual == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Select a catalogue charger or describe the charger for manual review");
		}
		if (request.pricePerHourPaise() == null || request.pricePerHourPaise() > 100_000_000L) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hourly price must be between 0 and 100000000 paise");
		}
		if (request.chargerModelId() != null && jdbc.queryForList(
				"SELECT id FROM charger_models WHERE id = ? AND catalogue_status <> 'DEPRECATED'",
				UUID.class, request.chargerModelId()).isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Charger model not found");
		}
		UUID id = UUID.randomUUID();
		double roundedLat = Math.rint(request.latitude() * 100.0) / 100.0;
		double roundedLon = Math.rint(request.longitude() * 100.0) / 100.0;
		jdbc.update("""
				INSERT INTO charger_listings (id, owner_user_id, charger_model_id, manual_charger_description,
				 title, physical_charger_confirmed, safety_requirements_acknowledged,
				 exact_latitude, exact_longitude, approximate_latitude, approximate_longitude,
				 address_private, price_per_hour_paise, verification_status, listing_status)
				VALUES (?, ?, ?, ?, ?, true, true, ?, ?, ?, ?, ?, ?, 'PENDING_REVIEW', 'PAUSED')
				""", id, user.userId(), request.chargerModelId(), manual, request.title().trim(),
				request.latitude(), request.longitude(), roundedLat, roundedLon, request.privateAddress().trim(),
				request.pricePerHourPaise());
		Boolean alreadyOwner = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM user_roles WHERE user_id = ? AND role = 'OWNER')",
				Boolean.class, user.userId());
		if (!Boolean.TRUE.equals(alreadyOwner)) {
			jdbc.update("INSERT INTO user_roles (user_id, role) VALUES (?, 'OWNER')", user.userId());
		}
		return mine(user).stream().filter(listing -> listing.id().equals(id)).findFirst().orElseThrow();
	}

	@PutMapping("/{id}/pause")
	@Transactional
	public ListingResponse pause(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id) {
		requireActiveAccount(user.userId());
		int updated = jdbc.update("UPDATE charger_listings SET listing_status = 'PAUSED', updated_at = now() WHERE id = ? AND owner_user_id = ? AND listing_status <> 'DEACTIVATED'",
				id, user.userId());
		if (updated == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
		return mine(user).stream().filter(listing -> listing.id().equals(id)).findFirst().orElseThrow();
	}

	@PutMapping("/{id}")
	@Transactional
	public ListingResponse update(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id,
			@Valid @RequestBody CreateListingRequest request) {
		requireActiveAccount(user.userId());
		requireOwnedListing(user.userId(), id, true);
		if (!Boolean.TRUE.equals(request.physicalChargerConfirmed()) || !Boolean.TRUE.equals(request.safetyRequirementsAcknowledged())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Confirm the physical charger and safety requirements before saving changes");
		}
		String manual = normalize(request.manualChargerDescription());
		if (request.chargerModelId() == null && manual == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a catalogue charger or describe the charger for manual review");
		}
		if (request.pricePerHourPaise() == null || request.pricePerHourPaise() > 100_000_000L) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hourly price must be between 0 and 100000000 paise");
		}
		if (request.chargerModelId() != null && jdbc.queryForList(
				"SELECT id FROM charger_models WHERE id = ? AND catalogue_status <> 'DEPRECATED'", UUID.class, request.chargerModelId()).isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Charger model not found");
		}
		Boolean hasLiveBookings = jdbc.queryForObject("""
				SELECT EXISTS (SELECT 1 FROM bookings WHERE listing_id = ? AND
					(status IN ('CONFIRMED','ARRIVED','IN_PROGRESS') OR
					(status IN ('PENDING_OWNER','AWAITING_PAYMENT') AND reservation_expires_at > now())))
				""", Boolean.class, id);
		if (Boolean.TRUE.equals(hasLiveBookings)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing details cannot change while bookings are active or awaiting a decision");
		}
		double roundedLat = Math.rint(request.latitude() * 100.0) / 100.0;
		double roundedLon = Math.rint(request.longitude() * 100.0) / 100.0;
		jdbc.update("""
				UPDATE charger_listings SET charger_model_id = ?, manual_charger_description = ?, title = ?,
				 physical_charger_confirmed = true, safety_requirements_acknowledged = true,
				 exact_latitude = ?, exact_longitude = ?, approximate_latitude = ?, approximate_longitude = ?,
				 address_private = ?, price_per_hour_paise = ?, verification_status = 'PENDING_REVIEW',
				 listing_status = 'PAUSED', updated_at = now() WHERE id = ? AND owner_user_id = ?
				""", request.chargerModelId(), manual, request.title().trim(), request.latitude(), request.longitude(),
				roundedLat, roundedLon, request.privateAddress().trim(), request.pricePerHourPaise(), id, user.userId());
		return mine(user).stream().filter(listing -> listing.id().equals(id)).findFirst().orElseThrow();
	}

	@GetMapping("/{id}/availability")
	public List<AvailabilityResponse> availability(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id) {
		requireOwnedListing(user.userId(), id, false);
		return availabilityRows(id);
	}

	@PostMapping("/{id}/availability")
	@ResponseStatus(HttpStatus.CREATED)
	@Transactional
	public AvailabilityResponse addAvailability(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id,
			@Valid @RequestBody AddAvailabilityRequest request) {
		requireActiveAccount(user.userId());
		requireOwnedListing(user.userId(), id, true);
		if (!"VERIFIED".equals(verificationStatus(id))) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Only verified listings can accept availability");
		}
		int min = request.minimumDurationMinutes() == null ? 30 : request.minimumDurationMinutes();
		int max = request.maximumDurationMinutes() == null ? 240 : request.maximumDurationMinutes();
		int step = request.durationStepMinutes() == null ? 30 : request.durationStepMinutes();
		long minutes = java.time.Duration.between(request.startAt(), request.endAt()).toMinutes();
		if (!request.endAt().isAfter(request.startAt()) || request.startAt().isBefore(java.time.Instant.now()) ||
				minutes > 1440 || minutes < min || min < 15 || min > 240 || max < min || max > 1440 || step < 15 || step > 60 ||
				(max - min) % step != 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Availability window or booking durations are invalid");
		}
		Integer overlaps = jdbc.queryForObject("SELECT count(*) FROM charger_availability WHERE listing_id = ? AND start_at < ? AND end_at > ?",
				Integer.class, id, JdbcTimes.timestamp(request.endAt()), JdbcTimes.timestamp(request.startAt()));
		if (overlaps != null && overlaps > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Availability windows cannot overlap");
		UUID slotId = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO charger_availability (id, listing_id, start_at, end_at,
				 minimum_duration_minutes, maximum_duration_minutes, duration_step_minutes)
				VALUES (?, ?, ?, ?, ?, ?, ?)
				""", slotId, id, JdbcTimes.timestamp(request.startAt()), JdbcTimes.timestamp(request.endAt()), min, max, step);
		return availabilityRows(id).stream().filter(window -> window.id().equals(slotId)).findFirst().orElseThrow();
	}

	@DeleteMapping("/{id}/availability/{availabilityId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Transactional
	public void removeAvailability(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id,
			@PathVariable UUID availabilityId) {
		requireActiveAccount(user.userId());
		requireOwnedListing(user.userId(), id, true);
		Boolean hasBookings = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM bookings WHERE availability_id = ?)",
				Boolean.class, availabilityId);
		if (Boolean.TRUE.equals(hasBookings)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Availability cannot be removed because booking history references it");
		}
		int deleted = jdbc.update("DELETE FROM charger_availability WHERE id = ? AND listing_id = ? AND start_at > now()", availabilityId, id);
		if (deleted == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Future availability window not found");
	}

	@PutMapping("/{id}/activate")
	@Transactional
	public ListingResponse activate(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id) {
		requireActiveAccount(user.userId());
		var owned = jdbc.query("SELECT verification_status FROM charger_listings WHERE id = ? AND owner_user_id = ? FOR UPDATE",
				(rs, row) -> rs.getString("verification_status"), id, user.userId());
		if (owned.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
		if (!"VERIFIED".equals(owned.getFirst())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing must be verified before activation");
		Integer futureWindows = jdbc.queryForObject("SELECT count(*) FROM charger_availability WHERE listing_id = ? AND end_at > now()",
				Integer.class, id);
		if (futureWindows == null || futureWindows == 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Add at least one future availability window before activation");
		}
		jdbc.update("UPDATE charger_listings SET listing_status = 'ACTIVE', updated_at = now() WHERE id = ?", id);
		return mine(user).stream().filter(listing -> listing.id().equals(id)).findFirst().orElseThrow();
	}

	private String verificationStatus(UUID id) {
		return jdbc.queryForObject("SELECT verification_status FROM charger_listings WHERE id = ?", String.class, id);
	}

	private List<AvailabilityResponse> availabilityRows(UUID id) {
		return jdbc.query("SELECT id, start_at, end_at, minimum_duration_minutes, maximum_duration_minutes, duration_step_minutes FROM charger_availability WHERE listing_id = ? ORDER BY start_at, id",
				(rs, row) -> new AvailabilityResponse(rs.getObject("id", UUID.class), rs.getTimestamp("start_at").toInstant(),
					rs.getTimestamp("end_at").toInstant(), rs.getInt("minimum_duration_minutes"),
					rs.getInt("maximum_duration_minutes"), rs.getInt("duration_step_minutes")), id);
	}

	private void requireOwnedListing(UUID ownerId, UUID listingId, boolean lock) {
		var found = lock
				? jdbc.query("SELECT id FROM charger_listings WHERE id = ? AND owner_user_id = ? FOR UPDATE", (rs, row) -> rs.getObject("id", UUID.class), listingId, ownerId)
				: jdbc.query("SELECT id FROM charger_listings WHERE id = ? AND owner_user_id = ?", (rs, row) -> rs.getObject("id", UUID.class), listingId, ownerId);
		if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found");
	}

	private static String normalize(String value) { return value == null || value.isBlank() ? null : value.trim(); }

	private void requireActiveAccount(UUID userId) {
		var active = jdbc.query("SELECT id FROM app_users WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
				(rs, row) -> rs.getObject("id", UUID.class), userId);
		if (active.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
	}

	public record OwnerListingDetails(UUID id, UUID chargerModelId, String manualChargerDescription, String title,
		String verificationStatus, String listingStatus, long pricePerHourPaise, double approximateLatitude,
		double approximateLongitude, Double latitude, Double longitude, String privateAddress, java.time.Instant createdAt) {}
}
