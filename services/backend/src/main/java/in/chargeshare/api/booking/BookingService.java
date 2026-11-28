package in.chargeshare.api.booking;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.booking.BookingDtos.*;
import in.chargeshare.api.config.JdbcTimes;

@Service
public class BookingService {
	private static final Duration OWNER_RESPONSE_TTL = Duration.ofMinutes(10);
	private static final Duration PAYMENT_TTL = Duration.ofMinutes(10);
	private final JdbcTemplate jdbc;
	private final CompatibilityVerifier compatibility;

	public BookingService(JdbcTemplate jdbc, CompatibilityVerifier compatibility) {
		this.jdbc = jdbc;
		this.compatibility = compatibility;
	}

	@Transactional
	public CreateBookingResult create(ChargeSharePrincipal driver, String idempotencyKey, CreateBookingRequest request) {
		if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9._:-]{8,128}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid Idempotency-Key header is required");
		}
		long requestedMinutes = wholeMinutes(request.startAt(), request.endAt());
		Instant now = Instant.now();
		if (request.startAt().isBefore(now.plus(OWNER_RESPONSE_TTL).plus(PAYMENT_TTL))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bookings must start at least 20 minutes in the future");
		}
		String fingerprint = fingerprint(request);
		var activeDriver = jdbc.query("SELECT id FROM app_users WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
				(rs, row) -> rs.getObject("id", UUID.class), driver.userId());
		if (activeDriver.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
		var prior = jdbc.query("SELECT request_fingerprint FROM bookings WHERE driver_user_id = ? AND idempotency_key = ?",
				(rs, row) -> rs.getString("request_fingerprint"), driver.userId(), idempotencyKey);
		if (!prior.isEmpty()) {
			if (!MessageDigest.isEqual(prior.getFirst().getBytes(StandardCharsets.US_ASCII), fingerprint.getBytes(StandardCharsets.US_ASCII))) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key was already used for a different booking request");
			}
			UUID existingId = jdbc.queryForObject("SELECT id FROM bookings WHERE driver_user_id = ? AND idempotency_key = ?",
					UUID.class, driver.userId(), idempotencyKey);
			expireIfRequired(existingId);
			return new CreateBookingResult(response(existingId), true);
		}

		var listings = jdbc.query("""
				SELECT owner_user_id, charger_model_id, title, verification_status, listing_status, price_per_hour_paise
				FROM charger_listings WHERE id = ? FOR UPDATE
				""", (rs, row) -> new Listing(rs.getObject("owner_user_id", UUID.class),
				rs.getObject("charger_model_id", UUID.class), rs.getString("title"),
				rs.getString("verification_status"), rs.getString("listing_status"), rs.getLong("price_per_hour_paise")),
				request.listingId());
		if (listings.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Charger listing not found");
		Listing listing = listings.getFirst();
		if (listing.ownerId().equals(driver.userId())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Owners cannot book their own listing");
		if (!"VERIFIED".equals(listing.verificationStatus()) || !"ACTIVE".equals(listing.listingStatus())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Listing is not available for booking");
		}
		if (listing.chargerModelId() == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Charger compatibility is not verified");

		var vehicles = jdbc.query("SELECT vehicle_model_year_id FROM user_vehicles WHERE id = ? AND user_id = ?",
				(rs, row) -> rs.getObject("vehicle_model_year_id", UUID.class), request.userVehicleId(), driver.userId());
		if (vehicles.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found in your garage");
		UUID vehicleYearId = vehicles.getFirst();
		if (vehicleYearId == null) throw new ResponseStatusException(HttpStatus.CONFLICT,
				"A manually entered vehicle needs verified catalogue compatibility before booking");
		if (!compatibility.isBookable(vehicleYearId, listing.chargerModelId())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Verified charger compatibility is required to book");
		}

		var slots = jdbc.query("""
				SELECT id, minimum_duration_minutes, maximum_duration_minutes, duration_step_minutes
				FROM charger_availability WHERE listing_id = ? AND start_at <= ? AND end_at >= ? FOR UPDATE
				""", (rs, row) -> new Availability(rs.getObject("id", UUID.class), rs.getInt("minimum_duration_minutes"),
				rs.getInt("maximum_duration_minutes"), rs.getInt("duration_step_minutes")),
				request.listingId(), JdbcTimes.timestamp(request.startAt()), JdbcTimes.timestamp(request.endAt()));
		Availability slot = slots.stream().filter(candidate -> supports(candidate, requestedMinutes)).findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Requested time is outside an allowed availability window"));

		expireListing(request.listingId());
		Integer overlaps = jdbc.queryForObject("""
				SELECT count(*) FROM bookings
				WHERE listing_id = ? AND start_at < ? AND end_at > ?
				  AND (status IN ('CONFIRMED', 'ARRIVED', 'IN_PROGRESS') OR
				       (status IN ('PENDING_OWNER', 'AWAITING_PAYMENT') AND reservation_expires_at > now()))
				""", Integer.class, request.listingId(), JdbcTimes.timestamp(request.endAt()), JdbcTimes.timestamp(request.startAt()));
		if (overlaps != null && overlaps > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Requested time overlaps another reservation");

		UUID id = UUID.randomUUID();
		String reference = id.toString().replace("-", "").substring(0, 16).toUpperCase(java.util.Locale.ROOT);
		Instant expiresAt = now.plus(OWNER_RESPONSE_TTL);
		long total = Math.multiplyExact(listing.hourlyPricePaise(), requestedMinutes);
		total = Math.floorDiv(Math.addExact(total, 59), 60);
		jdbc.update("""
				INSERT INTO bookings (id, public_reference, listing_id, owner_user_id, driver_user_id,
				 user_vehicle_id, vehicle_model_year_id, availability_id, idempotency_key, request_fingerprint,
				 start_at, end_at, status, quoted_hourly_price_paise, quoted_total_paise,
				 reservation_expires_at, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_OWNER', ?, ?, ?, ?, ?)
				""", id, reference, request.listingId(), listing.ownerId(), driver.userId(), request.userVehicleId(),
				vehicleYearId, slot.id(), idempotencyKey, fingerprint, JdbcTimes.timestamp(request.startAt()), JdbcTimes.timestamp(request.endAt()),
				listing.hourlyPricePaise(), total, JdbcTimes.timestamp(expiresAt), JdbcTimes.timestamp(now), JdbcTimes.timestamp(now));
		appendEvent(id, driver.userId(), "DRIVER", null, "PENDING_OWNER", "Booking request submitted; payment has not been collected");
		return new CreateBookingResult(response(id), false);
	}

	@Transactional
	public BookingResponse ownerDecision(ChargeSharePrincipal owner, UUID bookingId, OwnerDecisionRequest request) {
		var found = jdbc.query("SELECT owner_user_id, status, reservation_expires_at, payment_due_at, start_at FROM bookings WHERE id = ? FOR UPDATE",
				(rs, row) -> new BookingState(rs.getObject("owner_user_id", UUID.class), rs.getString("status"),
				rs.getTimestamp("reservation_expires_at").toInstant(), instant(rs.getTimestamp("payment_due_at")),
				rs.getTimestamp("start_at").toInstant()), bookingId);
		if (found.isEmpty() || !found.getFirst().ownerId().equals(owner.userId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		BookingState current = found.getFirst();
		String decision = request.decision().toUpperCase(java.util.Locale.ROOT);
		if (("PENDING_OWNER".equals(current.status()) || "AWAITING_PAYMENT".equals(current.status())) &&
				!current.expiresAt().isAfter(Instant.now())) {
			expire(bookingId, current.status(), "Reservation expired before owner action");
			return response(bookingId);
		}
		if (("ACCEPT".equals(decision) && "AWAITING_PAYMENT".equals(current.status())) ||
				("REJECT".equals(decision) && "REJECTED".equals(current.status()))) return response(bookingId);
		if (!"PENDING_OWNER".equals(current.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is no longer awaiting an owner decision");
		if ("ACCEPT".equals(decision)) {
			Instant dueAt = Instant.now().plus(PAYMENT_TTL);
			if (dueAt.isAfter(current.startAt())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough time remains to complete payment before the booking starts");
			transition(bookingId, "PENDING_OWNER", "AWAITING_PAYMENT", owner.userId(), "OWNER", request.note().trim(), dueAt, dueAt);
		} else {
			transition(bookingId, "PENDING_OWNER", "REJECTED", owner.userId(), "OWNER", request.note().trim(), Instant.now(), null);
		}
		return response(bookingId);
	}

	@Transactional
	public BookingResponse cancel(ChargeSharePrincipal driver, UUID bookingId) {
		var found = jdbc.query("SELECT driver_user_id, status, reservation_expires_at FROM bookings WHERE id = ? FOR UPDATE",
				(rs, row) -> new DriverBookingState(rs.getObject("driver_user_id", UUID.class), rs.getString("status"),
					rs.getTimestamp("reservation_expires_at").toInstant()), bookingId);
		if (found.isEmpty() || !found.getFirst().driverId().equals(driver.userId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		String current = found.getFirst().status();
		if ("CANCELLED".equals(current)) return response(bookingId);
		if (("PENDING_OWNER".equals(current) || "AWAITING_PAYMENT".equals(current)) &&
				!found.getFirst().expiresAt().isAfter(Instant.now())) {
			expire(bookingId, current, "Reservation expired before cancellation");
			return response(bookingId);
		}
		if (!"PENDING_OWNER".equals(current) && !"AWAITING_PAYMENT".equals(current)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking can no longer be cancelled through the unpaid flow");
		}
		transition(bookingId, current, "CANCELLED", driver.userId(), "DRIVER", "Cancelled by driver", Instant.now(), null);
		return response(bookingId);
	}

	@Transactional
	public BookingResponse confirmSession(ChargeSharePrincipal participant, UUID bookingId, SessionConfirmationRequest request) {
		var found = jdbc.query("SELECT driver_user_id, owner_user_id, status, start_at, end_at, driver_arrived_at, owner_arrived_at, driver_completed_at, owner_completed_at " +
				"FROM bookings WHERE id = ? FOR UPDATE", (rs, row) -> new SessionState(
					rs.getObject("driver_user_id", UUID.class), rs.getObject("owner_user_id", UUID.class), rs.getString("status"),
					rs.getTimestamp("start_at").toInstant(), rs.getTimestamp("end_at").toInstant(),
					rs.getTimestamp("driver_arrived_at") != null, rs.getTimestamp("owner_arrived_at") != null,
					rs.getTimestamp("driver_completed_at") != null, rs.getTimestamp("owner_completed_at") != null), bookingId);
		if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		SessionState current = found.getFirst();
		boolean isDriver = current.driverId().equals(participant.userId());
		boolean isOwner = current.ownerId().equals(participant.userId());
		if (!isDriver && !isOwner) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		String action = request.action().toUpperCase(java.util.Locale.ROOT);
		Instant now = Instant.now();
		if ("ARRIVE".equals(action)) {
			if (!List.of("CONFIRMED", "ARRIVED").contains(current.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only confirmed bookings can record arrival");
			boolean already = isDriver ? current.driverArrived() : current.ownerArrived();
			if (already) return response(bookingId);
			String column = isDriver ? "driver_arrived_at" : "owner_arrived_at";
			jdbc.update("UPDATE bookings SET " + column + " = ?, updated_at = now() WHERE id = ?", JdbcTimes.timestamp(now), bookingId);
			if ((isDriver && current.ownerArrived()) || (isOwner && current.driverArrived())) {
				transition(bookingId, "CONFIRMED", "ARRIVED", participant.userId(), isDriver ? "DRIVER" : "OWNER",
						"Both driver and owner confirmed arrival", now, null);
			} else {
				appendEvent(bookingId, participant.userId(), isDriver ? "DRIVER" : "OWNER", current.status(), current.status(),
						"Arrival confirmed; waiting for the other participant");
			}
			return response(bookingId);
		}
		if ("START".equals(action)) {
			if (List.of("IN_PROGRESS", "COMPLETED").contains(current.status())) return response(bookingId);
			if (!"ARRIVED".equals(current.status()) || !current.driverArrived() || !current.ownerArrived()) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Both participants must confirm arrival before starting");
			}
			if (now.isBefore(current.startAt()) || !now.isBefore(current.endAt())) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "The charging session can only start during the reserved booking window");
			}
			transition(bookingId, "ARRIVED", "IN_PROGRESS", participant.userId(), isDriver ? "DRIVER" : "OWNER",
					"Charging session started by participant confirmation", now, null);
			jdbc.update("UPDATE bookings SET session_started_at = ? WHERE id = ?", JdbcTimes.timestamp(now), bookingId);
			return response(bookingId);
		}
		if ("COMPLETE".equals(action)) {
			if ("COMPLETED".equals(current.status())) return response(bookingId);
			if (!"IN_PROGRESS".equals(current.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only an active session can be completed");
			boolean already = isDriver ? current.driverCompleted() : current.ownerCompleted();
			if (already) return response(bookingId);
			String column = isDriver ? "driver_completed_at" : "owner_completed_at";
			jdbc.update("UPDATE bookings SET " + column + " = ?, updated_at = now() WHERE id = ?", JdbcTimes.timestamp(now), bookingId);
			if ((isDriver && current.ownerCompleted()) || (isOwner && current.driverCompleted())) {
				transition(bookingId, "IN_PROGRESS", "COMPLETED", participant.userId(), isDriver ? "DRIVER" : "OWNER",
						"Both participants confirmed session completion", now, null);
			} else {
				appendEvent(bookingId, participant.userId(), isDriver ? "DRIVER" : "OWNER", "IN_PROGRESS", "IN_PROGRESS",
						"Completion confirmed; waiting for the other participant");
			}
			return response(bookingId);
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported session confirmation action");
	}

	@Transactional
	public ReviewCreateResult review(ChargeSharePrincipal driver, UUID bookingId, CreateReviewRequest request) {
		var activeDriver = jdbc.query("SELECT id FROM app_users WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
				(rs, row) -> rs.getObject("id", UUID.class), driver.userId());
		if (activeDriver.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
		if (request.rating() < 1 || request.rating() > 5 || (request.comment() != null && request.comment().length() > 1000)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rating or review length is invalid");
		}
		var found = jdbc.query("SELECT driver_user_id, listing_id, status FROM bookings WHERE id = ? FOR UPDATE",
				(rs, row) -> new ReviewBooking(rs.getObject("driver_user_id", UUID.class),
					rs.getObject("listing_id", UUID.class), rs.getString("status")), bookingId);
		if (found.isEmpty() || !found.getFirst().driverId().equals(driver.userId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Completed booking not found");
		}
		ReviewBooking booking = found.getFirst();
		if (!"COMPLETED".equals(booking.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only completed bookings can be reviewed");
		String comment = request.comment() == null || request.comment().isBlank() ? null : request.comment().trim();
		var prior = jdbc.query("SELECT id, rating, comment, created_at FROM booking_reviews WHERE booking_id = ?",
				(rs, row) -> new ReviewResponse(rs.getObject("id", UUID.class), bookingId, booking.listingId(), rs.getInt("rating"),
					rs.getString("comment"), rs.getTimestamp("created_at").toInstant()), bookingId);
		if (!prior.isEmpty()) {
			ReviewResponse existing = prior.getFirst();
			if (existing.rating() != request.rating() || !java.util.Objects.equals(existing.comment(), comment)) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "A different review was already submitted for this booking");
			}
			return new ReviewCreateResult(existing, true);
		}
		UUID reviewId = UUID.randomUUID();
		jdbc.update("INSERT INTO booking_reviews (id, booking_id, listing_id, reviewer_user_id, rating, comment) VALUES (?, ?, ?, ?, ?, ?)",
				reviewId, bookingId, booking.listingId(), driver.userId(), request.rating(), comment);
		ReviewResponse created = jdbc.queryForObject("SELECT id, booking_id, listing_id, rating, comment, created_at FROM booking_reviews WHERE id = ?",
				(rs, row) -> new ReviewResponse(rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
					rs.getObject("listing_id", UUID.class), rs.getInt("rating"), rs.getString("comment"), rs.getTimestamp("created_at").toInstant()), reviewId);
		return new ReviewCreateResult(created, false);
	}

	@Transactional
	public List<BookingResponse> driverHistory(ChargeSharePrincipal driver) {
		expireFor("driver_user_id", driver.userId());
		return jdbc.query("SELECT id FROM bookings WHERE driver_user_id = ? ORDER BY created_at DESC, id",
				(rs, row) -> rs.getObject("id", UUID.class), driver.userId()).stream().map(this::response).toList();
	}

	@Transactional
	public BookingResponse getForParticipant(ChargeSharePrincipal participant, UUID bookingId) {
		Boolean allowed = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM bookings WHERE id = ? AND (driver_user_id = ? OR owner_user_id = ?))",
				Boolean.class, bookingId, participant.userId(), participant.userId());
		if (!Boolean.TRUE.equals(allowed)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		expireIfRequired(bookingId);
		return response(bookingId);
	}

	@Transactional
	public List<BookingResponse> ownerHistory(ChargeSharePrincipal owner) {
		expireFor("owner_user_id", owner.userId());
		return jdbc.query("SELECT id FROM bookings WHERE owner_user_id = ? ORDER BY created_at DESC, id",
				(rs, row) -> rs.getObject("id", UUID.class), owner.userId()).stream().map(this::response).toList();
	}

	@Transactional
	public List<BookingEventResponse> events(ChargeSharePrincipal user, UUID bookingId) {
		Boolean participant = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM bookings WHERE id = ? AND (driver_user_id = ? OR owner_user_id = ?))",
				Boolean.class, bookingId, user.userId(), user.userId());
		if (!Boolean.TRUE.equals(participant)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		expireIfRequired(bookingId);
		return jdbc.query("SELECT id, actor_role, from_status, to_status, note, created_at FROM booking_events WHERE booking_id = ? ORDER BY created_at, id",
				(rs, row) -> new BookingEventResponse(rs.getObject("id", UUID.class), rs.getString("actor_role"),
					rs.getString("from_status"), rs.getString("to_status"), rs.getString("note"), rs.getTimestamp("created_at").toInstant()), bookingId);
	}

	private void expireFor(String userColumn, UUID userId) {
		if (!"driver_user_id".equals(userColumn) && !"owner_user_id".equals(userColumn)) throw new IllegalArgumentException("Unsupported user column");
		var expired = jdbc.query("SELECT id, status FROM bookings WHERE " + userColumn + " = ? AND status IN ('PENDING_OWNER','AWAITING_PAYMENT') AND reservation_expires_at <= now() FOR UPDATE",
				(rs, row) -> new Expired(rs.getObject("id", UUID.class), rs.getString("status")), userId);
		for (Expired item : expired) expire(item.id(), item.status(), "Reservation expired");
	}

	private void expireListing(UUID listingId) {
		var expired = jdbc.query("SELECT id, status FROM bookings WHERE listing_id = ? AND status IN ('PENDING_OWNER','AWAITING_PAYMENT') AND reservation_expires_at <= now() FOR UPDATE",
				(rs, row) -> new Expired(rs.getObject("id", UUID.class), rs.getString("status")), listingId);
		for (Expired item : expired) expire(item.id(), item.status(), "Reservation expired");
	}

	private void expireIfRequired(UUID bookingId) {
		var found = jdbc.query("SELECT status, reservation_expires_at FROM bookings WHERE id = ? FOR UPDATE",
				(rs, row) -> new DriverBookingState(null, rs.getString("status"), rs.getTimestamp("reservation_expires_at").toInstant()), bookingId);
		if (!found.isEmpty() && ("PENDING_OWNER".equals(found.getFirst().status()) || "AWAITING_PAYMENT".equals(found.getFirst().status())) &&
				!found.getFirst().expiresAt().isAfter(Instant.now())) {
			expire(bookingId, found.getFirst().status(), "Reservation expired");
		}
	}

	private void expire(UUID bookingId, String current, String note) {
		transition(bookingId, current, "EXPIRED", null, "SYSTEM", note, Instant.now(), null);
	}

	private void transition(UUID id, String expected, String next, UUID actor, String role, String note,
			Instant expiresAt, Instant paymentDueAt) {
		int updated = jdbc.update("UPDATE bookings SET status = ?, reservation_expires_at = ?, payment_due_at = ?, updated_at = now() WHERE id = ? AND status = ?",
			next, JdbcTimes.timestamp(expiresAt), JdbcTimes.timestamp(paymentDueAt), id, expected);
		if (updated != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking status changed; refresh and retry");
		appendEvent(id, actor, role, expected, next, note);
	}

	private void appendEvent(UUID bookingId, UUID actorId, String role, String from, String to, String note) {
		jdbc.update("INSERT INTO booking_events (id, booking_id, actor_user_id, actor_role, from_status, to_status, note) VALUES (?, ?, ?, ?, ?, ?, ?)",
				UUID.randomUUID(), bookingId, actorId, role, from, to, note);
	}

	private BookingResponse response(UUID id) {
		return jdbc.queryForObject("""
				SELECT b.id, b.public_reference, b.listing_id, l.title, b.start_at, b.end_at, b.status,
				       b.quoted_hourly_price_paise, b.quoted_total_paise, b.reservation_expires_at,
				       b.payment_due_at, b.created_at, b.driver_arrived_at, b.owner_arrived_at,
				       b.driver_completed_at, b.owner_completed_at,
				       EXISTS (SELECT 1 FROM booking_reviews br WHERE br.booking_id = b.id) AS driver_review_submitted,
				       CASE WHEN b.status IN ('CONFIRMED', 'ARRIVED', 'IN_PROGRESS', 'COMPLETED') THEN l.address_private ELSE NULL END AS access_address
				FROM bookings b JOIN charger_listings l ON l.id = b.listing_id WHERE b.id = ?
				""", (rs, row) -> new BookingResponse(rs.getObject("id", UUID.class), rs.getString("public_reference"),
				rs.getObject("listing_id", UUID.class), rs.getString("title"), rs.getTimestamp("start_at").toInstant(),
				rs.getTimestamp("end_at").toInstant(), rs.getString("status"), rs.getLong("quoted_hourly_price_paise"),
				rs.getLong("quoted_total_paise"), rs.getTimestamp("reservation_expires_at").toInstant(),
				instant(rs.getTimestamp("payment_due_at")), rs.getTimestamp("created_at").toInstant(),
				rs.getString("access_address"), rs.getTimestamp("driver_arrived_at") != null, rs.getTimestamp("owner_arrived_at") != null,
				rs.getTimestamp("driver_completed_at") != null, rs.getTimestamp("owner_completed_at") != null,
				rs.getBoolean("driver_review_submitted")), id);
	}

	private static long wholeMinutes(Instant start, Instant end) {
		if (start == null || end == null || !start.isAfter(Instant.now()) || !end.isAfter(start) ||
				start.getEpochSecond() % 60 != 0 || end.getEpochSecond() % 60 != 0 || start.getNano() != 0 || end.getNano() != 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking times must be a future whole-minute interval");
		}
		long minutes = Duration.between(start, end).toMinutes();
		if (minutes < 15 || minutes > 1440) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking duration must be 15 minutes to 24 hours");
		return minutes;
	}

	private static boolean supports(Availability slot, long duration) {
		return duration >= slot.minimum() && duration <= slot.maximum() && (duration - slot.minimum()) % slot.step() == 0;
	}

	private static String fingerprint(CreateBookingRequest request) {
		try {
			byte[] bytes = MessageDigest.getInstance("SHA-256").digest((request.listingId() + "|" + request.userVehicleId() + "|" +
				request.startAt() + "|" + request.endAt()).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(bytes);
		} catch (java.security.NoSuchAlgorithmException impossible) {
			throw new IllegalStateException("SHA-256 is unavailable", impossible);
		}
	}

	private static Instant instant(Timestamp value) { return value == null ? null : value.toInstant(); }
	private record Listing(UUID ownerId, UUID chargerModelId, String title, String verificationStatus, String listingStatus, long hourlyPricePaise) {}
	private record Availability(UUID id, int minimum, int maximum, int step) {}
	private record BookingState(UUID ownerId, String status, Instant expiresAt, Instant paymentDueAt, Instant startAt) {}
	private record DriverBookingState(UUID driverId, String status, Instant expiresAt) {}
	private record SessionState(UUID driverId, UUID ownerId, String status, Instant startAt, Instant endAt,
			boolean driverArrived, boolean ownerArrived,
			boolean driverCompleted, boolean ownerCompleted) {}
	private record ReviewBooking(UUID driverId, UUID listingId, String status) {}
	private record Expired(UUID id, String status) {}
}
