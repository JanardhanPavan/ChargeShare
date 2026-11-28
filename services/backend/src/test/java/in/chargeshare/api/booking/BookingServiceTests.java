package in.chargeshare.api.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.booking.BookingDtos.CreateBookingRequest;
import in.chargeshare.api.booking.BookingDtos.OwnerDecisionRequest;

class BookingServiceTests {
	private static final AtomicInteger DB_IDS = new AtomicInteger();
	private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000801");
	private static final UUID DRIVER_ID = UUID.fromString("00000000-0000-0000-0000-000000000802");
	private static final UUID VEHICLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000803");
	private static final UUID VEHICLE_YEAR_ID = UUID.fromString("00000000-0000-0000-0000-000000000804");
	private static final UUID LISTING_ID = UUID.fromString("00000000-0000-0000-0000-000000000805");
	private static final UUID CHARGER_ID = UUID.fromString("00000000-0000-0000-0000-000000000806");
	private static final UUID SECOND_DRIVER_ID = UUID.fromString("00000000-0000-0000-0000-000000000807");
	private static final UUID SECOND_VEHICLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000808");
	private final ChargeSharePrincipal driver = principal(DRIVER_ID, "DRIVER");
	private final ChargeSharePrincipal owner = principal(OWNER_ID, "OWNER");
	private JdbcTemplate jdbc;
	private TransactionTemplate transactions;
	private BookingService service;
	private Instant availableStart;

	@BeforeEach
	void setUp() {
		var dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:booking_test_" + DB_IDS.incrementAndGet() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
		jdbc = new JdbcTemplate(dataSource);
		transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
		jdbc.execute("CREATE TABLE app_users (id UUID PRIMARY KEY, deleted_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE user_vehicles (id UUID PRIMARY KEY, user_id UUID, vehicle_model_year_id UUID)");
		jdbc.execute("CREATE TABLE charger_listings (id UUID PRIMARY KEY, owner_user_id UUID, charger_model_id UUID, title VARCHAR(120), address_private VARCHAR(300), verification_status VARCHAR(20), listing_status VARCHAR(20), price_per_hour_paise BIGINT)");
		jdbc.execute("CREATE TABLE charger_availability (id UUID PRIMARY KEY, listing_id UUID, start_at TIMESTAMP WITH TIME ZONE, end_at TIMESTAMP WITH TIME ZONE, minimum_duration_minutes SMALLINT, maximum_duration_minutes SMALLINT, duration_step_minutes SMALLINT)");
		jdbc.execute("CREATE TABLE bookings (id UUID PRIMARY KEY, public_reference VARCHAR(16) UNIQUE, listing_id UUID, owner_user_id UUID, driver_user_id UUID, user_vehicle_id UUID, vehicle_model_year_id UUID, availability_id UUID, idempotency_key VARCHAR(128), request_fingerprint CHAR(64), start_at TIMESTAMP WITH TIME ZONE, end_at TIMESTAMP WITH TIME ZONE, status VARCHAR(30), quoted_hourly_price_paise BIGINT, quoted_total_paise BIGINT, reservation_expires_at TIMESTAMP WITH TIME ZONE, payment_due_at TIMESTAMP WITH TIME ZONE, driver_arrived_at TIMESTAMP WITH TIME ZONE, owner_arrived_at TIMESTAMP WITH TIME ZONE, session_started_at TIMESTAMP WITH TIME ZONE, driver_completed_at TIMESTAMP WITH TIME ZONE, owner_completed_at TIMESTAMP WITH TIME ZONE, created_at TIMESTAMP WITH TIME ZONE, updated_at TIMESTAMP WITH TIME ZONE, UNIQUE (driver_user_id, idempotency_key))");
		jdbc.execute("CREATE TABLE booking_events (id UUID PRIMARY KEY, booking_id UUID, actor_user_id UUID, actor_role VARCHAR(20), from_status VARCHAR(30), to_status VARCHAR(30), note VARCHAR(1000), created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.execute("CREATE TABLE booking_reviews (id UUID PRIMARY KEY, booking_id UUID UNIQUE, listing_id UUID, reviewer_user_id UUID, rating SMALLINT CHECK (rating BETWEEN 1 AND 5), comment VARCHAR(1000), created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.update("INSERT INTO app_users (id) VALUES (?)", OWNER_ID);
		jdbc.update("INSERT INTO app_users (id) VALUES (?)", DRIVER_ID);
		jdbc.update("INSERT INTO app_users (id) VALUES (?)", SECOND_DRIVER_ID);
		jdbc.update("INSERT INTO user_vehicles (id, user_id, vehicle_model_year_id) VALUES (?, ?, ?)", VEHICLE_ID, DRIVER_ID, VEHICLE_YEAR_ID);
		jdbc.update("INSERT INTO user_vehicles (id, user_id, vehicle_model_year_id) VALUES (?, ?, ?)", SECOND_VEHICLE_ID, SECOND_DRIVER_ID, VEHICLE_YEAR_ID);
		jdbc.update("INSERT INTO charger_listings (id, owner_user_id, charger_model_id, title, verification_status, listing_status, price_per_hour_paise) VALUES (?, ?, ?, 'Verified home charger', 'VERIFIED', 'ACTIVE', 6000)", LISTING_ID, OWNER_ID, CHARGER_ID);
		availableStart = Instant.ofEpochSecond(((Instant.now().getEpochSecond() / 60) + 60) * 60);
		jdbc.update("INSERT INTO charger_availability (id, listing_id, start_at, end_at, minimum_duration_minutes, maximum_duration_minutes, duration_step_minutes) VALUES (?, ?, ?, ?, 30, 240, 30)",
				UUID.randomUUID(), LISTING_ID, availableStart, availableStart.plusSeconds(18_000));
		service = new BookingService(jdbc, (vehicleYear, charger) -> true);
	}

	@Test
	void createsPendingOwnerReservationAndSameIdempotencyKeyReplays() {
		CreateBookingRequest request = request(LISTING_ID, VEHICLE_ID, availableStart, 60);
		var created = transactions.execute(status -> service.create(driver, "booking-key-0001", request));
		var replay = transactions.execute(status -> service.create(driver, "booking-key-0001", request));
		assertEquals("PENDING_OWNER", created.booking().status());
		assertEquals(6000, created.booking().quotedTotalPaise());
		assertTrue(!created.replayed());
		assertTrue(replay.replayed());
		assertEquals(created.booking().id(), replay.booking().id());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class));
		assertEquals("PENDING_OWNER", jdbc.queryForObject("SELECT to_status FROM booking_events", String.class));
	}

	@Test
	void idempotencyKeyCannotBeReusedForAnotherRequestAndOverlapsConflict() {
		CreateBookingRequest first = request(LISTING_ID, VEHICLE_ID, availableStart, 60);
		transactions.execute(status -> service.create(driver, "booking-key-0002", first));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.create(driver,
				"booking-key-0002", request(LISTING_ID, VEHICLE_ID, availableStart.plusSeconds(3600), 60))));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.create(driver,
				"booking-key-0003", request(LISTING_ID, VEHICLE_ID, availableStart.plusSeconds(1800), 60))));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class));
	}

	@Test
	void ownerAcceptanceWaitsForPaymentAndDoesNotConfirmBooking() {
		var created = transactions.execute(status -> service.create(driver, "booking-key-0004", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		var accepted = transactions.execute(status -> service.ownerDecision(owner, created.booking().id(), new OwnerDecisionRequest("ACCEPT", "Can provide access")));
		var replay = transactions.execute(status -> service.ownerDecision(owner, created.booking().id(), new OwnerDecisionRequest("ACCEPT", "Retry")));
		assertEquals("AWAITING_PAYMENT", accepted.status());
		assertEquals(accepted.status(), replay.status());
		assertTrue(accepted.paymentDueAt().isAfter(Instant.now()));
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM booking_events", Integer.class));
	}

	@Test
	void ownerCanRejectAndDriverCanCancelBeforePaymentWithIdempotentRetry() {
		var rejected = transactions.execute(status -> service.create(driver, "booking-key-0005", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		assertEquals("REJECTED", transactions.execute(status -> service.ownerDecision(owner, rejected.booking().id(),
				new OwnerDecisionRequest("REJECT", "Unable to host"))).status());
		var cancellable = transactions.execute(status -> service.create(driver, "booking-key-0006", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		assertEquals("CANCELLED", transactions.execute(status -> service.cancel(driver, cancellable.booking().id())).status());
		assertEquals("CANCELLED", transactions.execute(status -> service.cancel(driver, cancellable.booking().id())).status());
	}

	@Test
	void expiredReservationsAreAuditedAndUnknownCompatibilityBlocksBooking() {
		var created = transactions.execute(status -> service.create(driver, "booking-key-0007", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		jdbc.update("UPDATE bookings SET reservation_expires_at = ? WHERE id = ?", Instant.now().minusSeconds(1), created.booking().id());
		assertEquals("EXPIRED", transactions.execute(status -> service.driverHistory(driver)).getFirst().status());
		assertEquals("SYSTEM", jdbc.queryForObject("SELECT actor_role FROM booking_events WHERE to_status = 'EXPIRED'", String.class));
		var incompatible = new BookingService(jdbc, (vehicleYear, charger) -> false);
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> incompatible.create(driver,
				"booking-key-0008", request(LISTING_ID, VEHICLE_ID, availableStart, 60))));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class));
	}

	@Test
	void manuallyEnteredVehicleCannotBookBeforeCompatibilityIsVerified() {
		jdbc.update("UPDATE user_vehicles SET vehicle_model_year_id = NULL WHERE id = ?", VEHICLE_ID);
		ResponseStatusException error = assertThrows(ResponseStatusException.class,
				() -> transactions.execute(status -> service.create(driver, "manual-vehicle-booking-001",
						request(LISTING_ID, VEHICLE_ID, availableStart, 60))));
		assertEquals(409, error.getStatusCode().value());
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class));
	}

	@Test
	void onlyTheCorrectOwnerOrDriverCanTransitionBooking() {
		var created = transactions.execute(status -> service.create(driver, "booking-key-0009", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		ChargeSharePrincipal other = principal(UUID.randomUUID(), "DRIVER");
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.ownerDecision(other,
				created.booking().id(), new OwnerDecisionRequest("ACCEPT", "Not the owner"))));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.cancel(owner, created.booking().id())));
		assertEquals("PENDING_OWNER", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, created.booking().id()));
	}

	@Test
	void nonParticipantsCannotReadOrMutateAnotherUsersBooking() {
		var created = transactions.execute(status -> service.create(driver, "booking-access-0001", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		UUID id = created.booking().id();
		ChargeSharePrincipal outsider = principal(SECOND_DRIVER_ID, "DRIVER");

		assertNotFound(() -> transactions.execute(status -> service.getForParticipant(outsider, id)));
		assertNotFound(() -> transactions.execute(status -> service.events(outsider, id)));
		assertNotFound(() -> transactions.execute(status -> service.ownerDecision(outsider, id,
				new OwnerDecisionRequest("ACCEPT", "Unauthorized"))));
		assertNotFound(() -> transactions.execute(status -> service.cancel(outsider, id)));
		assertNotFound(() -> transactions.execute(status -> service.confirmSession(outsider, id,
				new BookingDtos.SessionConfirmationRequest("ARRIVE"))));
		assertNotFound(() -> transactions.execute(status -> service.review(outsider, id,
				new BookingDtos.CreateReviewRequest(5, "Unauthorized review"))));

		assertEquals("PENDING_OWNER", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE booking_id = ?", Integer.class, id));
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM booking_reviews WHERE booking_id = ?", Integer.class, id));
	}

	@Test
	void privateAddressIsHiddenUntilBookingIsConfirmed() {
		var created = transactions.execute(status -> service.create(driver, "booking-key-0010", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		assertNull(transactions.execute(status -> service.getForParticipant(driver, created.booking().id()).accessAddress()));
		jdbc.update("UPDATE charger_listings SET address_private = 'Private charger address' WHERE id = ?", LISTING_ID);
		jdbc.update("UPDATE bookings SET status = 'CONFIRMED' WHERE id = ?", created.booking().id());
		assertEquals("Private charger address", transactions.execute(status -> service.getForParticipant(driver, created.booking().id()).accessAddress()));
	}

	@Test
	void sessionRequiresBothArrivalAndCompletionConfirmationsAndRetriesAreSafe() {
		var created = transactions.execute(status -> service.create(driver, "booking-session-0001", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		UUID id = created.booking().id();
		jdbc.update("UPDATE bookings SET status = 'CONFIRMED' WHERE id = ?", id);
		var waiting = transactions.execute(status -> service.confirmSession(driver, id, new BookingDtos.SessionConfirmationRequest("ARRIVE")));
		assertEquals("CONFIRMED", waiting.status());
		assertEquals("ARRIVED", transactions.execute(status -> service.confirmSession(owner, id, new BookingDtos.SessionConfirmationRequest("ARRIVE"))).status());
		assertEquals("ARRIVED", transactions.execute(status -> service.confirmSession(driver, id, new BookingDtos.SessionConfirmationRequest("ARRIVE"))).status());
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.confirmSession(driver, id,
				new BookingDtos.SessionConfirmationRequest("START"))));
		Instant sessionStart = Instant.now().minusSeconds(60);
		jdbc.update("UPDATE bookings SET start_at = ?, end_at = ? WHERE id = ?", sessionStart, sessionStart.plusSeconds(3600), id);
		assertEquals("IN_PROGRESS", transactions.execute(status -> service.confirmSession(driver, id, new BookingDtos.SessionConfirmationRequest("START"))).status());
		assertEquals("IN_PROGRESS", transactions.execute(status -> service.confirmSession(owner, id, new BookingDtos.SessionConfirmationRequest("COMPLETE"))).status());
		assertEquals("COMPLETED", transactions.execute(status -> service.confirmSession(driver, id, new BookingDtos.SessionConfirmationRequest("COMPLETE"))).status());
		assertEquals("COMPLETED", transactions.execute(status -> service.confirmSession(owner, id, new BookingDtos.SessionConfirmationRequest("COMPLETE"))).status());
		assertEquals(6, jdbc.queryForObject("SELECT count(*) FROM booking_events", Integer.class));
	}

	@Test
	void sessionCannotStartAfterTheReservedWindowEnds() {
		var created = transactions.execute(status -> service.create(driver, "booking-session-0003", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		UUID id = created.booking().id();
		jdbc.update("UPDATE bookings SET status = 'ARRIVED', driver_arrived_at = now(), owner_arrived_at = now(), start_at = ?, end_at = ? WHERE id = ?",
			Instant.now().minusSeconds(3600), Instant.now().minusSeconds(1), id);
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.confirmSession(driver, id,
				new BookingDtos.SessionConfirmationRequest("START"))));
		assertEquals("ARRIVED", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id));
	}

	@Test
	void sessionCannotStartBeforeBothArriveOrBeControlledByNonparticipant() {
		var created = transactions.execute(status -> service.create(driver, "booking-session-0002", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		UUID id = created.booking().id();
		jdbc.update("UPDATE bookings SET status = 'CONFIRMED' WHERE id = ?", id);
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.confirmSession(driver, id, new BookingDtos.SessionConfirmationRequest("START"))));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.confirmSession(principal(UUID.randomUUID(), "DRIVER"), id,
				new BookingDtos.SessionConfirmationRequest("ARRIVE"))));
		assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id));
	}

	@Test
	void onlyDriverCanReviewCompletedBookingAndIdenticalRetryReplays() {
		var created = transactions.execute(status -> service.create(driver, "booking-review-0001", request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		UUID id = created.booking().id();
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.review(driver, id,
				new BookingDtos.CreateReviewRequest(5, "Great"))));
		jdbc.update("UPDATE bookings SET status = 'COMPLETED' WHERE id = ?", id);
		var review = transactions.execute(status -> service.review(driver, id, new BookingDtos.CreateReviewRequest(5, "  Great charger  ")));
		var replay = transactions.execute(status -> service.review(driver, id, new BookingDtos.CreateReviewRequest(5, "Great charger")));
		assertEquals(5, review.review().rating());
		assertEquals("Great charger", review.review().comment());
		assertTrue(!review.replayed());
		assertTrue(replay.replayed());
		assertEquals(review.review().id(), replay.review().id());
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.review(driver, id,
				new BookingDtos.CreateReviewRequest(4, "Great charger"))));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.review(owner, id,
				new BookingDtos.CreateReviewRequest(5, "Owner self-review"))));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_reviews", Integer.class));
	}

	@Test
	void concurrentDriversCannotReserveOverlappingTime() throws Exception {
		var secondDriver = principal(SECOND_DRIVER_ID, "DRIVER");
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(2);
		try {
			var first = executor.submit(() -> concurrentCreate(driver, "booking-race-0001", VEHICLE_ID, ready, begin));
			var second = executor.submit(() -> concurrentCreate(secondDriver, "booking-race-0002", SECOND_VEHICLE_ID, ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			begin.countDown();
			int successes = first.get(10, TimeUnit.SECONDS) + second.get(10, TimeUnit.SECONDS);
			assertEquals(1, successes);
			assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class));
		} finally {
			begin.countDown();
			executor.shutdownNow();
		}
	}

	@Test
	void concurrentRetriesWithTheSameIdempotencyKeyCreateOneBooking() throws Exception {
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(2);
		try {
			var first = executor.submit(() -> concurrentIdempotentCreate(ready, begin));
			var second = executor.submit(() -> concurrentIdempotentCreate(ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			begin.countDown();
			var firstResult = first.get(10, TimeUnit.SECONDS);
			var secondResult = second.get(10, TimeUnit.SECONDS);
			assertEquals(firstResult.booking().id(), secondResult.booking().id());
			assertEquals(1, (firstResult.replayed() ? 0 : 1) + (secondResult.replayed() ? 0 : 1));
			assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class));
			assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events", Integer.class));
		} finally {
			begin.countDown();
			executor.shutdownNow();
		}
	}

	@Test
	void concurrentFinalSessionConfirmationsCompleteExactlyOnce() throws Exception {
		var created = transactions.execute(status -> service.create(driver, "booking-session-race-01",
				request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
		UUID id = created.booking().id();
		jdbc.update("UPDATE bookings SET status = 'IN_PROGRESS', session_started_at = now() WHERE id = ?", id);
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(2);
		try {
			var driverResult = executor.submit(() -> concurrentComplete(driver, id, ready, begin));
			var ownerResult = executor.submit(() -> concurrentComplete(owner, id, ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			begin.countDown();
			assertTrue(List.of("IN_PROGRESS", "COMPLETED").contains(driverResult.get(10, TimeUnit.SECONDS).status()));
			assertTrue(List.of("IN_PROGRESS", "COMPLETED").contains(ownerResult.get(10, TimeUnit.SECONDS).status()));
			assertEquals("COMPLETED", transactions.execute(status -> service.getForParticipant(driver, id)).status());
			assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE booking_id = ? AND to_status = 'COMPLETED'", Integer.class, id));
			assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE id = ? AND driver_completed_at IS NOT NULL AND owner_completed_at IS NOT NULL", Integer.class, id));
		} finally {
			begin.countDown();
			executor.shutdownNow();
		}
	}

	private int concurrentCreate(ChargeSharePrincipal principal, String key, UUID vehicle,
			CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrency test start timed out");
		try {
			transactions.execute(status -> service.create(principal, key, request(LISTING_ID, vehicle, availableStart, 60)));
			return 1;
		} catch (ResponseStatusException conflict) {
			if (conflict.getStatusCode().value() != 409) throw conflict;
			return 0;
		}
	}

	private BookingDtos.CreateBookingResult concurrentIdempotentCreate(CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Idempotent race start timed out");
		return transactions.execute(status -> service.create(driver, "booking-idempotency-race-01",
				request(LISTING_ID, VEHICLE_ID, availableStart, 60)));
	}

	private BookingDtos.BookingResponse concurrentComplete(ChargeSharePrincipal principal, UUID bookingId,
			CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Session race start timed out");
		return transactions.execute(status -> service.confirmSession(principal, bookingId,
				new BookingDtos.SessionConfirmationRequest("COMPLETE")));
	}

	private static void assertNotFound(Runnable operation) {
		ResponseStatusException error = assertThrows(ResponseStatusException.class, operation::run);
		assertEquals(404, error.getStatusCode().value());
	}

	private static CreateBookingRequest request(UUID listing, UUID vehicle, Instant start, int durationMinutes) {
		return new CreateBookingRequest(listing, vehicle, start, start.plusSeconds(durationMinutes * 60L));
	}

	private static ChargeSharePrincipal principal(UUID id, String role) {
		return new ChargeSharePrincipal(id, UUID.randomUUID(), "+9198765" + id.toString().substring(28), role, List.of(role));
	}
}
