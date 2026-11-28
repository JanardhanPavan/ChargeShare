package in.chargeshare.api.payment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.notification.NotificationEventService;
import in.chargeshare.api.payment.PaymentDtos.PaymentResponse;
import in.chargeshare.api.payment.PaymentDtos.ProviderEventResult;
import in.chargeshare.api.payment.PaymentDtos.ProviderPaymentEvent;

@Service
@Profile("!production & (dev | test)")
@ConditionalOnProperty(prefix = "chargeshare.payments.mock", name = "enabled", havingValue = "true")
public class PaymentService {
	private final JdbcTemplate jdbc;
	private final PaymentProvider provider;
	private final MockPaymentProvider mockProvider;
	private final NotificationEventService notifications;

	public PaymentService(JdbcTemplate jdbc, PaymentProvider provider, MockPaymentProvider mockProvider,
			NotificationEventService notifications) {
		this.jdbc = jdbc;
		this.provider = provider;
		this.mockProvider = mockProvider;
		this.notifications = notifications;
	}

	@Transactional
	public PaymentResponse initiate(ChargeSharePrincipal driver, UUID bookingId, String idempotencyKey) {
		if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9._:-]{8,128}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid Idempotency-Key header is required");
		}
		var bookings = jdbc.query("SELECT driver_user_id, status, quoted_total_paise, payment_due_at, reservation_expires_at FROM bookings WHERE id = ? FOR UPDATE",
			(rs, row) -> new BookingPayment(rs.getObject("driver_user_id", UUID.class), rs.getString("status"),
				rs.getLong("quoted_total_paise"), instant(rs.getTimestamp("payment_due_at")),
				rs.getTimestamp("reservation_expires_at").toInstant()), bookingId);
		if (bookings.isEmpty() || !bookings.getFirst().driverId().equals(driver.userId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		}
		BookingPayment booking = bookings.getFirst();
		String fingerprint = fingerprint(bookingId, booking.amountPaise());
		var prior = jdbc.query("SELECT id, request_fingerprint FROM payment_attempts WHERE booking_id = ? AND idempotency_key = ?",
			(rs, row) -> new PriorPayment(rs.getObject("id", UUID.class), rs.getString("request_fingerprint")), bookingId, idempotencyKey);
		if (!prior.isEmpty()) {
			if (!MessageDigest.isEqual(prior.getFirst().fingerprint().getBytes(StandardCharsets.US_ASCII), fingerprint.getBytes(StandardCharsets.US_ASCII))) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key was already used for a different payment request");
			}
			return response(prior.getFirst().id(), true);
		}
		if (!"AWAITING_PAYMENT".equals(booking.status()) || booking.paymentDueAt() == null ||
				!booking.paymentDueAt().isAfter(java.time.Instant.now()) || !booking.reservationExpiresAt().isAfter(java.time.Instant.now())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not within its payment window");
		}

		UUID paymentId = UUID.randomUUID();
		String reference = provider.createPaymentReference(paymentId);
		jdbc.update("""
			INSERT INTO payment_attempts (id, booking_id, provider, provider_payment_reference, idempotency_key,
			 request_fingerprint, amount_paise, currency, status)
			VALUES (?, ?, ?, ?, ?, ?, ?, 'INR', 'INITIATED')
			""", paymentId, bookingId, provider.name(), reference, idempotencyKey, fingerprint, booking.amountPaise());
		notifications.publish(driver.userId(), "payment:" + paymentId + ":initiated", "PAYMENT_INITIATED",
			"Checkout ready", "Complete the mock checkout before the booking payment window closes.", bookingId, paymentId);
		return response(paymentId, false);
	}

	@Transactional(readOnly = true)
	public PaymentResponse getForDriver(ChargeSharePrincipal driver, UUID paymentId) {
		Boolean allowed = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM payment_attempts p JOIN bookings b ON b.id = p.booking_id WHERE p.id = ? AND b.driver_user_id = ?)",
			Boolean.class, paymentId, driver.userId());
		if (!Boolean.TRUE.equals(allowed)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment attempt not found");
		return response(paymentId, false);
	}

	@Transactional
	public PaymentResponse simulateSuccess(ChargeSharePrincipal driver, UUID paymentId) {
		var found = jdbc.query("SELECT p.provider_payment_reference, p.amount_paise FROM payment_attempts p JOIN bookings b ON b.id = p.booking_id WHERE p.id = ? AND b.driver_user_id = ?",
			(rs, row) -> new PaymentSeed(rs.getString("provider_payment_reference"), rs.getLong("amount_paise")), paymentId, driver.userId());
		if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment attempt not found");
		PaymentSeed seed = found.getFirst();
		ProviderPaymentEvent event = mockProvider.simulatedSuccess(paymentId, seed.reference(), seed.amountPaise());
		ProviderEventResult result = applyProviderEvent(event, mockProvider.sign(event));
		return result.payment();
	}

	@Transactional
	public ProviderEventResult applyProviderEvent(ProviderPaymentEvent event, String signature) {
		if (event == null || !provider.verifyCallback(event, signature)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Payment callback signature is invalid");
		}
		var seedRows = jdbc.query("SELECT booking_id FROM payment_attempts WHERE id = ?",
			(rs, row) -> rs.getObject("booking_id", UUID.class), event.paymentAttemptId());
		if (seedRows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment attempt not found");
		UUID bookingId = seedRows.getFirst();
		var bookingRows = jdbc.query("SELECT owner_user_id, driver_user_id, status, payment_due_at, reservation_expires_at FROM bookings WHERE id = ? FOR UPDATE",
			(rs, row) -> new LockedBooking(rs.getObject("owner_user_id", UUID.class), rs.getObject("driver_user_id", UUID.class), rs.getString("status"),
				instant(rs.getTimestamp("payment_due_at")), rs.getTimestamp("reservation_expires_at").toInstant()), bookingId);
		var paymentRows = jdbc.query("SELECT provider, provider_payment_reference, amount_paise, currency, status FROM payment_attempts WHERE id = ? FOR UPDATE",
			(rs, row) -> new LockedPayment(rs.getString("provider"), rs.getString("provider_payment_reference"),
				rs.getLong("amount_paise"), rs.getString("currency"), rs.getString("status")), event.paymentAttemptId());
		if (bookingRows.isEmpty() || paymentRows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment attempt not found");
		LockedBooking booking = bookingRows.getFirst();
		LockedPayment payment = paymentRows.getFirst();
		if (!provider.name().equals(payment.provider()) || !payment.reference().equals(event.providerPaymentReference()) ||
				payment.amountPaise() != event.amountPaise() || !payment.currency().equals(event.currency())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment callback does not match the recorded payment");
		}
		String payloadFingerprint = fingerprint(event);
		var priorEvent = jdbc.query("SELECT payload_fingerprint FROM payment_provider_events WHERE provider = ? AND provider_event_id = ?",
			(rs, row) -> rs.getString("payload_fingerprint"), provider.name(), event.eventId());
		if (!priorEvent.isEmpty()) {
			if (!MessageDigest.isEqual(priorEvent.getFirst().getBytes(StandardCharsets.US_ASCII), payloadFingerprint.getBytes(StandardCharsets.US_ASCII))) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Provider event ID was reused with a different payload");
			}
			return new ProviderEventResult(response(event.paymentAttemptId(), true), true);
		}

		String nextPaymentStatus = payment.status();
		String storedOutcome = event.outcome();
		if ("FAILED".equals(event.outcome())) {
			if ("INITIATED".equals(payment.status())) {
				nextPaymentStatus = "FAILED";
				notifications.publish(booking.driverId(), "payment:" + event.paymentAttemptId() + ":failed", "PAYMENT_FAILED",
					"Payment did not complete", "No successful payment was recorded. You may retry while the booking payment window is open.",
					bookingId, event.paymentAttemptId());
			}
			else storedOutcome = "IGNORED_AFTER_FINAL_PAYMENT";
		} else if ("CAPTURED".equals(event.outcome())) {
			if ("INITIATED".equals(payment.status()) && "AWAITING_PAYMENT".equals(booking.status()) &&
					booking.paymentDueAt() != null && booking.paymentDueAt().isAfter(java.time.Instant.now()) &&
					booking.reservationExpiresAt().isAfter(java.time.Instant.now())) {
				nextPaymentStatus = "CAPTURED";
				int changed = jdbc.update("UPDATE bookings SET status = 'CONFIRMED', updated_at = now() WHERE id = ? AND status = 'AWAITING_PAYMENT'", bookingId);
				if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking status changed while payment was being confirmed");
				bookingEvent(bookingId, "AWAITING_PAYMENT", "CONFIRMED", "Verified mock provider callback; no real funds were moved");
				publishPaymentNotification(booking, event.paymentAttemptId(), "PAYMENT_CAPTURED", "Payment confirmed",
					"The development payment simulation confirmed the booking. No real money was moved.", bookingId);
			} else if ("INITIATED".equals(payment.status())) {
				nextPaymentStatus = "CONFIRMED".equals(booking.status()) ? "DUPLICATE_SUCCESS" : "LATE_SUCCESS";
				if ("AWAITING_PAYMENT".equals(booking.status())) {
					jdbc.update("UPDATE bookings SET status = 'EXPIRED', reservation_expires_at = now(), updated_at = now() WHERE id = ? AND status = 'AWAITING_PAYMENT'", bookingId);
					bookingEvent(bookingId, "AWAITING_PAYMENT", "EXPIRED", "Payment callback arrived after the payment window; reconciliation required");
				}
				storedOutcome = nextPaymentStatus;
				if ("LATE_SUCCESS".equals(nextPaymentStatus)) {
					publishPaymentNotification(booking, event.paymentAttemptId(), "PAYMENT_RECONCILIATION_REQUIRED",
						"Payment needs review", "A late payment event arrived after the booking payment window and requires support review.", bookingId);
				}
			} else {
				storedOutcome = "IGNORED_AFTER_FINAL_PAYMENT";
			}
		}
		jdbc.update("UPDATE payment_attempts SET status = ?, updated_at = now() WHERE id = ?", nextPaymentStatus, event.paymentAttemptId());
		jdbc.update("INSERT INTO payment_provider_events (id, provider, provider_event_id, payment_attempt_id, payload_fingerprint, outcome) VALUES (?, ?, ?, ?, ?, ?)",
			UUID.randomUUID(), provider.name(), event.eventId(), event.paymentAttemptId(), payloadFingerprint, storedOutcome);
		return new ProviderEventResult(response(event.paymentAttemptId(), false), false);
	}

	private PaymentResponse response(UUID id, boolean replayed) {
		return jdbc.queryForObject("""
			SELECT p.id, p.booking_id, p.provider, p.provider_payment_reference, p.amount_paise,
			 p.currency, p.status, p.created_at, b.status AS booking_status
			FROM payment_attempts p JOIN bookings b ON b.id = p.booking_id WHERE p.id = ?
			""", (rs, row) -> new PaymentResponse(rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
				rs.getString("provider"), "SIMULATED_NO_MONEY_MOVED", rs.getString("provider_payment_reference"),
				rs.getLong("amount_paise"), rs.getString("currency"), rs.getString("status"),
				"Mock checkout; no real payment will be taken", rs.getTimestamp("created_at").toInstant(), rs.getString("booking_status"), replayed), id);
	}

	private void bookingEvent(UUID bookingId, String from, String to, String note) {
		jdbc.update("INSERT INTO booking_events (id, booking_id, actor_user_id, actor_role, from_status, to_status, note) VALUES (?, ?, NULL, 'SYSTEM', ?, ?, ?)",
			UUID.randomUUID(), bookingId, from, to, note);
	}

	private void publishPaymentNotification(LockedBooking booking, UUID paymentId, String eventType, String title,
			String message, UUID bookingId) {
		String eventKey = "payment:" + paymentId + ":" + eventType.toLowerCase(java.util.Locale.ROOT);
		notifications.publish(booking.driverId(), eventKey, eventType, title, message, bookingId, paymentId);
		notifications.publish(booking.ownerId(), eventKey, eventType, title, message, bookingId, paymentId);
	}

	private static String fingerprint(UUID bookingId, long amountPaise) {
		return sha256(bookingId + "|" + amountPaise + "|INR");
	}
	private static String fingerprint(ProviderPaymentEvent event) {
		return sha256(canonicalPart(event.eventId()) + canonicalPart(event.paymentAttemptId().toString()) +
			canonicalPart(event.providerPaymentReference()) + canonicalPart(Long.toString(event.amountPaise())) +
			canonicalPart(event.currency()) + canonicalPart(event.outcome()));
	}
	private static String canonicalPart(String value) { return value.length() + ":" + value; }
	private static String sha256(String value) {
		try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
		catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException("SHA-256 is unavailable", impossible); }
	}
	private static java.time.Instant instant(Timestamp value) { return value == null ? null : value.toInstant(); }
	private record BookingPayment(UUID driverId, String status, long amountPaise,
		java.time.Instant paymentDueAt, java.time.Instant reservationExpiresAt) {}
	private record PriorPayment(UUID id, String fingerprint) {}
	private record PaymentSeed(String reference, long amountPaise) {}
	private record LockedBooking(UUID ownerId, UUID driverId, String status, java.time.Instant paymentDueAt,
		java.time.Instant reservationExpiresAt) {}
	private record LockedPayment(String provider, String reference, long amountPaise, String currency, String status) {}
}
