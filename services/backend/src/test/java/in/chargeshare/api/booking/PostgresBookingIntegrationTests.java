package in.chargeshare.api.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.ChargeshareApiApplication;
import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.booking.BookingDtos.CreateBookingRequest;
import in.chargeshare.api.booking.BookingDtos.CreateReviewRequest;
import in.chargeshare.api.booking.BookingDtos.OwnerDecisionRequest;
import in.chargeshare.api.booking.BookingDtos.SessionConfirmationRequest;
import in.chargeshare.api.compatibility.CompatibilityService;
import in.chargeshare.api.discovery.DiscoveryRepository;
import in.chargeshare.api.payment.MockPaymentProvider;
import in.chargeshare.api.payment.PaymentDtos.ProviderPaymentEvent;
import in.chargeshare.api.payment.PaymentDtos.ProviderEventResult;
import in.chargeshare.api.payment.PaymentService;

/**
 * Optional real-PostgreSQL acceptance checks. These are enabled only when
 * -Dchargeshare.postgres.integration=true is passed and must target a disposable test database.
 */
@SpringBootTest(classes = ChargeshareApiApplication.class)
@ActiveProfiles("test")
@Import(PostgresBookingIntegrationTests.CompatibilityTestConfiguration.class)
@EnabledIfSystemProperty(named = "chargeshare.postgres.integration", matches = "true")
class PostgresBookingIntegrationTests {
	private static final UUID OWNER_ID = UUID.randomUUID();
	private static final UUID DRIVER_ONE_ID = UUID.randomUUID();
	private static final UUID DRIVER_TWO_ID = UUID.randomUUID();
	private static final UUID VEHICLE_YEAR_ID = UUID.randomUUID();
	private static final UUID VEHICLE_ONE_ID = UUID.randomUUID();
	private static final UUID VEHICLE_TWO_ID = UUID.randomUUID();
	private static final UUID LISTING_ID = UUID.randomUUID();
	private static final UUID AVAILABILITY_ID = UUID.randomUUID();
	private static final UUID SOURCE_ID = UUID.randomUUID();
	private static final UUID VEHICLE_MANUFACTURER_ID = UUID.randomUUID();
	private static final UUID VEHICLE_MODEL_ID = UUID.randomUUID();
	private static final UUID VEHICLE_VARIANT_ID = UUID.randomUUID();
	private static final UUID CHARGER_MANUFACTURER_ID = UUID.randomUUID();
	private static final UUID CHARGER_MODEL_ID = UUID.randomUUID();
	private static final Instant AVAILABLE_START = Instant.ofEpochSecond(((Instant.now().getEpochSecond() / 60) + 120) * 60);

	@Autowired private JdbcTemplate jdbc;
	@Autowired private BookingService bookings;
	@Autowired private PaymentService payments;
	@Autowired private MockPaymentProvider paymentProvider;
	@Autowired private CompatibilityService compatibility;
	@Autowired private DiscoveryRepository discovery;
	@Autowired private PlatformTransactionManager transactionManager;
	private TransactionTemplate transactions;

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> setting("chargeshare.postgres.url", "CHARGESHARE_POSTGRES_TEST_URL",
				"jdbc:postgresql://127.0.0.1:15432/chargeshare_test"));
		registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
		registry.add("spring.datasource.username", () -> setting("chargeshare.postgres.username", "CHARGESHARE_POSTGRES_TEST_USERNAME", "chargeshare_test_runner"));
		registry.add("spring.datasource.password", () -> setting("chargeshare.postgres.password", "CHARGESHARE_POSTGRES_TEST_PASSWORD", "chargeshare_test_runner_local_2026"));
		registry.add("spring.flyway.enabled", () -> true);
		registry.add("spring.sql.init.mode", () -> "never");
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
		registry.add("chargeshare.payments.mock.enabled", () -> true);
		registry.add("chargeshare.payments.mock.webhook-secret", () -> "postgres-integration-test-secret-only-0123456789");
	}

	@BeforeEach
	void seedPostgresFixture() {
		transactions = new TransactionTemplate(transactionManager);
		jdbc.update("INSERT INTO catalogue_sources (id, source_name, source_uri, source_type) VALUES (?, ?, ?, 'OTHER')",
				SOURCE_ID, "Integration test fixture", "https://example.invalid/chargeshare-test/" + SOURCE_ID);
		jdbc.update("INSERT INTO vehicle_manufacturers (id, slug, display_name) VALUES (?, ?, ?)",
				VEHICLE_MANUFACTURER_ID, "integration-" + VEHICLE_MANUFACTURER_ID, "Integration Fixture Vehicle Maker");
		jdbc.update("INSERT INTO vehicle_models (id, manufacturer_id, slug, display_name, category, source_id) VALUES (?, ?, ?, ?, 'FOUR_WHEELER', ?)",
				VEHICLE_MODEL_ID, VEHICLE_MANUFACTURER_ID, "fixture-model", "Fixture EV", SOURCE_ID);
		jdbc.update("INSERT INTO vehicle_variants (id, model_id, slug, display_name, source_id) VALUES (?, ?, ?, ?, ?)",
				VEHICLE_VARIANT_ID, VEHICLE_MODEL_ID, "fixture-variant", "Fixture EV Standard", SOURCE_ID);
		jdbc.update("INSERT INTO vehicle_model_years (id, variant_id, model_year, source_id, catalogue_status) VALUES (?, ?, 2026, ?, 'VERIFIED')",
				VEHICLE_YEAR_ID, VEHICLE_VARIANT_ID, SOURCE_ID);
		jdbc.update("INSERT INTO charger_manufacturers (id, slug, display_name) VALUES (?, ?, ?)",
				CHARGER_MANUFACTURER_ID, "integration-" + CHARGER_MANUFACTURER_ID, "Integration Fixture Charger Maker");
		jdbc.update("INSERT INTO charger_models (id, manufacturer_id, slug, display_name, source_id, catalogue_status) VALUES (?, ?, ?, ?, ?, 'VERIFIED')",
				CHARGER_MODEL_ID, CHARGER_MANUFACTURER_ID, "fixture-charger", "Fixture Charger", SOURCE_ID);
		insertUser(OWNER_ID);
		insertUser(DRIVER_ONE_ID);
		insertUser(DRIVER_TWO_ID);
		jdbc.update("INSERT INTO user_vehicles (id, user_id, vehicle_model_year_id, label) VALUES (?, ?, ?, ?)",
				VEHICLE_ONE_ID, DRIVER_ONE_ID, VEHICLE_YEAR_ID, "Integration fixture one");
		jdbc.update("INSERT INTO user_vehicles (id, user_id, vehicle_model_year_id, label) VALUES (?, ?, ?, ?)",
				VEHICLE_TWO_ID, DRIVER_TWO_ID, VEHICLE_YEAR_ID, "Integration fixture two");
		jdbc.update("""
				INSERT INTO charger_listings (id, owner_user_id, charger_model_id, title, physical_charger_confirmed,
				 safety_requirements_acknowledged, exact_latitude, exact_longitude, approximate_latitude,
				 approximate_longitude, address_private, price_per_hour_paise, verification_status, listing_status)
				VALUES (?, ?, ?, 'PostgreSQL booking fixture', true, true, 17.385, 78.487, 17.39, 78.49,
				 'Test-only private address', 6000, 'VERIFIED', 'ACTIVE')
				""", LISTING_ID, OWNER_ID, CHARGER_MODEL_ID);
		jdbc.update("""
				INSERT INTO charger_availability (id, listing_id, start_at, end_at, minimum_duration_minutes,
				 maximum_duration_minutes, duration_step_minutes)
				VALUES (?, ?, ?, ?, 30, 240, 30)
				""", AVAILABILITY_ID, LISTING_ID, java.sql.Timestamp.from(AVAILABLE_START),
				java.sql.Timestamp.from(AVAILABLE_START.plusSeconds(18_000)));
	}

	@AfterEach
	void removePostgresFixture() {
		jdbc.update("DELETE FROM user_notifications WHERE booking_id IN (SELECT id FROM bookings WHERE listing_id = ?)", LISTING_ID);
		jdbc.update("DELETE FROM booking_events WHERE booking_id IN (SELECT id FROM bookings WHERE listing_id = ?)", LISTING_ID);
		jdbc.update("DELETE FROM payment_provider_events WHERE payment_attempt_id IN (SELECT id FROM payment_attempts WHERE booking_id IN (SELECT id FROM bookings WHERE listing_id = ?))", LISTING_ID);
		jdbc.update("DELETE FROM payment_attempts WHERE booking_id IN (SELECT id FROM bookings WHERE listing_id = ?)", LISTING_ID);
		jdbc.update("DELETE FROM booking_reviews WHERE listing_id = ?", LISTING_ID);
		jdbc.update("DELETE FROM bookings WHERE listing_id = ?", LISTING_ID);
		jdbc.update("DELETE FROM charger_availability WHERE listing_id = ?", LISTING_ID);
		jdbc.update("DELETE FROM charger_listings WHERE id = ?", LISTING_ID);
		jdbc.update("DELETE FROM user_vehicles WHERE id IN (?, ?)", VEHICLE_ONE_ID, VEHICLE_TWO_ID);
		jdbc.update("DELETE FROM app_users WHERE id IN (?, ?, ?)", OWNER_ID, DRIVER_ONE_ID, DRIVER_TWO_ID);
		jdbc.update("DELETE FROM charger_models WHERE id = ?", CHARGER_MODEL_ID);
		jdbc.update("DELETE FROM charger_manufacturers WHERE id = ?", CHARGER_MANUFACTURER_ID);
		jdbc.update("DELETE FROM vehicle_model_years WHERE id = ?", VEHICLE_YEAR_ID);
		jdbc.update("DELETE FROM vehicle_variants WHERE id = ?", VEHICLE_VARIANT_ID);
		jdbc.update("DELETE FROM vehicle_models WHERE id = ?", VEHICLE_MODEL_ID);
		jdbc.update("DELETE FROM vehicle_manufacturers WHERE id = ?", VEHICLE_MANUFACTURER_ID);
		jdbc.update("DELETE FROM catalogue_sources WHERE id = ?", SOURCE_ID);
	}

	@Test
	void concurrentDriversCannotReserveTheSameWindow() throws Exception {
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> concurrentCreate(driver(DRIVER_ONE_ID), VEHICLE_ONE_ID, "pg-race-one-001", ready, begin));
			var second = executor.submit(() -> concurrentCreate(driver(DRIVER_TWO_ID), VEHICLE_TWO_ID, "pg-race-two-002", ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS), "Both booking attempts should be ready before the race begins");
			begin.countDown();
			assertEquals(1, first.get(10, TimeUnit.SECONDS) + second.get(10, TimeUnit.SECONDS));
		}
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE listing_id = ?", Integer.class, LISTING_ID));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events e JOIN bookings b ON b.id = e.booking_id WHERE b.listing_id = ?", Integer.class, LISTING_ID));
	}

	@Test
	void concurrentSameKeyRetriesReturnOneBookingAndOneReplay() throws Exception {
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> concurrentIdempotentCreate(ready, begin));
			var second = executor.submit(() -> concurrentIdempotentCreate(ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS), "Both idempotent requests should be ready before the race begins");
			begin.countDown();
			var firstResult = first.get(10, TimeUnit.SECONDS);
			var secondResult = second.get(10, TimeUnit.SECONDS);
			assertEquals(firstResult.booking().id(), secondResult.booking().id());
			assertEquals(1, (firstResult.replayed() ? 0 : 1) + (secondResult.replayed() ? 0 : 1));
		}
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE listing_id = ?", Integer.class, LISTING_ID));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events e JOIN bookings b ON b.id = e.booking_id WHERE b.listing_id = ?", Integer.class, LISTING_ID));
	}

	@Test
	void concurrentFinalSessionConfirmationsCompleteExactlyOnce() throws Exception {
		var created = transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-session-race-001", request(VEHICLE_ONE_ID)));
		UUID bookingId = created.booking().id();
		jdbc.update("UPDATE bookings SET status = 'IN_PROGRESS', session_started_at = now() WHERE id = ?", bookingId);
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var driverResult = executor.submit(() -> concurrentComplete(driver(DRIVER_ONE_ID), bookingId, ready, begin));
			var ownerResult = executor.submit(() -> concurrentComplete(owner(), bookingId, ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS), "Both completion confirmations should be ready before the race begins");
			begin.countDown();
			assertTrue(List.of("IN_PROGRESS", "COMPLETED").contains(driverResult.get(10, TimeUnit.SECONDS).status()));
			assertTrue(List.of("IN_PROGRESS", "COMPLETED").contains(ownerResult.get(10, TimeUnit.SECONDS).status()));
		}
		assertEquals("COMPLETED", transactions.execute(status -> bookings.getForParticipant(driver(DRIVER_ONE_ID), bookingId)).status());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE booking_id = ? AND to_status = 'COMPLETED'", Integer.class, bookingId));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE id = ? AND driver_completed_at IS NOT NULL AND owner_completed_at IS NOT NULL", Integer.class, bookingId));
	}

	@Test
	void postgisDiscoveryFiltersPaginatesAndSortsMatchingChargers() {
		Instant requestedEnd = AVAILABLE_START.plusSeconds(1_800);
		var page = discovery.findNearby(17.385, 78.487, 5_000, AVAILABLE_START, requestedEnd,
				10, 0, "PRICE", 5_000L, 7_000L, CHARGER_MODEL_ID);
		assertEquals(1L, page.total());
		assertEquals(1, page.items().size());
		assertEquals(LISTING_ID, page.items().getFirst().listingId());
		assertTrue(page.items().getFirst().distanceMetres() < 5_000);
		assertTrue(!page.hasMore());
	}

	@Test
	void idempotentReplayOwnerAcceptanceAndCancellationUsePostgresState() {
		CreateBookingRequest request = request(VEHICLE_ONE_ID);
		var created = transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-idempotency-001", request));
		var replay = transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-idempotency-001", request));
		assertEquals("PENDING_OWNER", created.booking().status());
		assertEquals(6000, created.booking().quotedTotalPaise());
		assertTrue(replay.replayed());
		assertEquals(created.booking().id(), replay.booking().id());

		var accepted = transactions.execute(status -> bookings.ownerDecision(owner(), created.booking().id(),
				new OwnerDecisionRequest("ACCEPT", "PostgreSQL integration test")));
		assertEquals("AWAITING_PAYMENT", accepted.status());
		assertTrue(accepted.paymentDueAt().isAfter(Instant.now()));

		var cancelled = transactions.execute(status -> bookings.cancel(driver(DRIVER_ONE_ID), created.booking().id()));
		assertEquals("CANCELLED", cancelled.status());
		var nextDriver = transactions.execute(status -> bookings.create(driver(DRIVER_TWO_ID), "pg-next-window-001", request(VEHICLE_TWO_ID)));
		assertEquals("PENDING_OWNER", nextDriver.booking().status());
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE listing_id = ?", Integer.class, LISTING_ID));
	}

	@Test
	void expiredReservationIsAuditedAndReleasesTheWindow() {
		var created = transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-expiry-check-001", request(VEHICLE_ONE_ID)));
		jdbc.update("UPDATE bookings SET reservation_expires_at = ? WHERE id = ?",
				java.sql.Timestamp.from(Instant.now().minusSeconds(1)), created.booking().id());

		var history = transactions.execute(status -> bookings.driverHistory(driver(DRIVER_ONE_ID)));
		assertEquals("EXPIRED", history.getFirst().status());
		assertEquals("SYSTEM", jdbc.queryForObject("SELECT actor_role FROM booking_events WHERE booking_id = ? AND to_status = 'EXPIRED'",
				String.class, created.booking().id()));

		var nextDriver = transactions.execute(status -> bookings.create(driver(DRIVER_TWO_ID), "pg-expiry-rebook-01", request(VEHICLE_TWO_ID)));
		assertEquals("PENDING_OWNER", nextDriver.booking().status());
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE listing_id = ?", Integer.class, LISTING_ID));
	}

	@Test
	void signedPaymentCallbackConfirmsOnceAndProtectsProviderEventIdempotency() {
		var created = transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-pay-callback-001", request(VEHICLE_ONE_ID)));
		transactions.execute(status -> bookings.ownerDecision(owner(), created.booking().id(),
				new OwnerDecisionRequest("ACCEPT", "Payment callback integration test")));
		var payment = transactions.execute(status -> payments.initiate(driver(DRIVER_ONE_ID), created.booking().id(), "pg-pay-attempt-001"));
		var replayedAttempt = transactions.execute(status -> payments.initiate(driver(DRIVER_ONE_ID), created.booking().id(), "pg-pay-attempt-001"));
		assertEquals(payment.id(), replayedAttempt.id());
		assertTrue(replayedAttempt.replayed());
		assertEquals("SIMULATED_NO_MONEY_MOVED", payment.mode());

		var event = new ProviderPaymentEvent("pg-provider-event-001", payment.id(), payment.providerPaymentReference(), 6000, "INR", "CAPTURED");
		var callback = transactions.execute(status -> payments.applyProviderEvent(event, paymentProvider.sign(event)));
		var duplicate = transactions.execute(status -> payments.applyProviderEvent(event, paymentProvider.sign(event)));
		assertEquals("CAPTURED", callback.payment().status());
		assertEquals("CONFIRMED", callback.payment().bookingStatus());
		assertTrue(duplicate.replayed());
		assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, created.booking().id()));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE booking_id = ? AND to_status = 'CONFIRMED'",
				Integer.class, created.booking().id()));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM payment_provider_events WHERE payment_attempt_id = ?", Integer.class, payment.id()));

		var changedPayload = new ProviderPaymentEvent(event.eventId(), payment.id(), payment.providerPaymentReference(), 6000, "INR", "FAILED");
		org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
				() -> transactions.execute(status -> payments.applyProviderEvent(changedPayload, paymentProvider.sign(changedPayload))));
	}

	@Test
	void concurrentDuplicatePaymentWebhookCreatesOneConfirmationAndNotificationPair() throws Exception {
		var created = transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-pay-race-booking-001", request(VEHICLE_ONE_ID)));
		transactions.execute(status -> bookings.ownerDecision(owner(), created.booking().id(),
				new OwnerDecisionRequest("ACCEPT", "Webhook race integration test")));
		var payment = transactions.execute(status -> payments.initiate(driver(DRIVER_ONE_ID), created.booking().id(), "pg-pay-race-attempt-001"));
		var event = new ProviderPaymentEvent("pg-pay-race-event-001", payment.id(), payment.providerPaymentReference(), 6000, "INR", "CAPTURED");
		String signature = paymentProvider.sign(event);
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> concurrentPaymentWebhook(event, signature, ready, begin));
			var second = executor.submit(() -> concurrentPaymentWebhook(event, signature, ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS), "Both webhook deliveries should be ready before the race begins");
			begin.countDown();
			var firstResult = first.get(10, TimeUnit.SECONDS);
			var secondResult = second.get(10, TimeUnit.SECONDS);
			assertEquals(1, (firstResult.replayed() ? 1 : 0) + (secondResult.replayed() ? 1 : 0));
		}
		assertEquals("CONFIRMED", transactions.execute(status -> bookings.getForParticipant(driver(DRIVER_ONE_ID), created.booking().id())).status());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM payment_provider_events WHERE provider_event_id = ?", Integer.class, event.eventId()));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE booking_id = ? AND to_status = 'CONFIRMED'", Integer.class, created.booking().id()));
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM user_notifications WHERE payment_attempt_id = ? AND event_type = 'PAYMENT_CAPTURED'", Integer.class, payment.id()));
	}

	@Test
	void confirmedPaymentSupportsTwoPartySessionAndSingleDriverReview() {
		var created = transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-session-review-001", request(VEHICLE_ONE_ID)));
		transactions.execute(status -> bookings.ownerDecision(owner(), created.booking().id(),
				new OwnerDecisionRequest("ACCEPT", "Session lifecycle integration test")));
		var payment = transactions.execute(status -> payments.initiate(driver(DRIVER_ONE_ID), created.booking().id(), "pg-session-pay-001"));
		var event = new ProviderPaymentEvent("pg-session-event-001", payment.id(), payment.providerPaymentReference(), 6000, "INR", "CAPTURED");
		transactions.execute(status -> payments.applyProviderEvent(event, paymentProvider.sign(event)));

		UUID bookingId = created.booking().id();
		Instant sessionStart = Instant.now().minusSeconds(60);
		jdbc.update("UPDATE bookings SET start_at = ?, end_at = ? WHERE id = ?", java.sql.Timestamp.from(sessionStart),
				java.sql.Timestamp.from(sessionStart.plusSeconds(3600)), bookingId);
		assertEquals("CONFIRMED", transactions.execute(status -> bookings.confirmSession(driver(DRIVER_ONE_ID), bookingId,
				new SessionConfirmationRequest("ARRIVE"))).status());
		assertEquals("ARRIVED", transactions.execute(status -> bookings.confirmSession(owner(), bookingId,
				new SessionConfirmationRequest("ARRIVE"))).status());
		assertEquals("IN_PROGRESS", transactions.execute(status -> bookings.confirmSession(driver(DRIVER_ONE_ID), bookingId,
				new SessionConfirmationRequest("START"))).status());
		assertEquals("IN_PROGRESS", transactions.execute(status -> bookings.confirmSession(driver(DRIVER_ONE_ID), bookingId,
				new SessionConfirmationRequest("COMPLETE"))).status());
		assertEquals("COMPLETED", transactions.execute(status -> bookings.confirmSession(owner(), bookingId,
				new SessionConfirmationRequest("COMPLETE"))).status());
		var review = transactions.execute(status -> bookings.review(driver(DRIVER_ONE_ID), bookingId,
				new CreateReviewRequest(5, "Session completed successfully")));
		var replay = transactions.execute(status -> bookings.review(driver(DRIVER_ONE_ID), bookingId,
				new CreateReviewRequest(5, "Session completed successfully")));
		assertTrue(replay.replayed());
		assertEquals(review.review().id(), replay.review().id());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_reviews WHERE booking_id = ?", Integer.class, bookingId));
	}

	@Test
	void verifiedStarterCatalogueHasSourceBackedTypeTwoCompatibility() {
		UUID vehicleYearId = jdbc.queryForObject("""
				SELECT y.id FROM vehicle_model_years y
				JOIN vehicle_variants v ON v.id = y.variant_id
				JOIN vehicle_models m ON m.id = v.model_id
				WHERE m.slug = 'comet-ev' AND v.slug = 'executive' AND y.model_year = 2024
				""", UUID.class);
		UUID chargerId = jdbc.queryForObject("SELECT id FROM charger_models WHERE slug = 'portable-ev-charger-3-3kw'", UUID.class);

		var result = compatibility.assess(vehicleYearId, chargerId);
		assertEquals("COMPATIBLE", result.outcome());
		assertTrue(result.bookable());
		assertEquals("VERIFIED_MATCH", result.reason());
		assertEquals(3, result.evidenceSources().size());
		assertTrue(result.evidenceSources().stream().anyMatch(source -> source.uri().contains("mgmotor.co.in")));
		assertTrue(result.evidenceSources().stream().anyMatch(source -> source.uri().equals("https://www.statiq.in/3.3kw")));
		assertTrue(result.evidenceSources().stream().anyMatch(source -> source.uri().equals("https://webstore.iec.ch/en/publication/86317")));
	}

	private int concurrentCreate(ChargeSharePrincipal principal, UUID vehicleId, String key,
			CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrency test start timed out");
		try {
			transactions.execute(status -> bookings.create(principal, key, request(vehicleId)));
			return 1;
		} catch (ResponseStatusException conflict) {
			if (conflict.getStatusCode().value() != 409) throw conflict;
			return 0;
		}
	}

	private BookingDtos.CreateBookingResult concurrentIdempotentCreate(CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Idempotent race start timed out");
		return transactions.execute(status -> bookings.create(driver(DRIVER_ONE_ID), "pg-idempotency-race-001", request(VEHICLE_ONE_ID)));
	}

	private BookingDtos.BookingResponse concurrentComplete(ChargeSharePrincipal principal, UUID bookingId,
			CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Session race start timed out");
		return transactions.execute(status -> bookings.confirmSession(principal, bookingId,
				new SessionConfirmationRequest("COMPLETE")));
	}

	private ProviderEventResult concurrentPaymentWebhook(ProviderPaymentEvent event, String signature,
			CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Webhook race start timed out");
		return transactions.execute(status -> payments.applyProviderEvent(event, signature));
	}

	private void insertUser(UUID id) {
		String phone = "+91" + String.format("%010d", Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 10_000_000_000L));
		jdbc.update("INSERT INTO app_users (id, phone_e164) VALUES (?, ?)", id, phone);
	}

	private static CreateBookingRequest request(UUID vehicleId) {
		return new CreateBookingRequest(LISTING_ID, vehicleId, AVAILABLE_START, AVAILABLE_START.plusSeconds(3600));
	}

	private static ChargeSharePrincipal driver(UUID id) {
		return new ChargeSharePrincipal(id, UUID.randomUUID(), "+919000000001", "DRIVER", List.of("DRIVER"));
	}

	private static ChargeSharePrincipal owner() {
		return new ChargeSharePrincipal(OWNER_ID, UUID.randomUUID(), "+919000000002", "OWNER", List.of("OWNER"));
	}

	private static String setting(String systemProperty, String environmentVariable, String fallback) {
		String property = System.getProperty(systemProperty);
		if (property != null && !property.isBlank()) return property;
		String environment = System.getenv(environmentVariable);
		return environment == null || environment.isBlank() ? fallback : environment;
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class CompatibilityTestConfiguration {
		@Bean
		@Primary
		CompatibilityVerifier testCompatibilityVerifier() {
			return (vehicleModelYearId, chargerModelId) -> true;
		}
	}
}
