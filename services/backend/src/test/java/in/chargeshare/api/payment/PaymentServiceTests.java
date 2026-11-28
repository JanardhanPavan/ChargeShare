package in.chargeshare.api.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.notification.NotificationEventService;
import in.chargeshare.api.payment.PaymentDtos.ProviderPaymentEvent;

class PaymentServiceTests {
	private static final AtomicInteger DB_IDS = new AtomicInteger();
	private static final UUID DRIVER_ID = UUID.fromString("00000000-0000-0000-0000-000000000901");
	private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000902");
	private static final UUID BOOKING_ID = UUID.fromString("00000000-0000-0000-0000-000000000903");
	private final ChargeSharePrincipal driver = new ChargeSharePrincipal(DRIVER_ID, UUID.randomUUID(), "+919876500901", "DRIVER", List.of("DRIVER"));
	private JdbcTemplate jdbc;
	private TransactionTemplate transactions;
	private MockPaymentProvider provider;
	private PaymentService service;

	@BeforeEach
	void setUp() {
		var source = new JdbcDataSource();
		source.setURL("jdbc:h2:mem:payment_test_" + DB_IDS.incrementAndGet() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
		jdbc = new JdbcTemplate(source);
		transactions = new TransactionTemplate(new DataSourceTransactionManager(source));
		jdbc.execute("CREATE TABLE bookings (id UUID PRIMARY KEY, public_reference VARCHAR(16), owner_user_id UUID, driver_user_id UUID, status VARCHAR(30), quoted_total_paise BIGINT, payment_due_at TIMESTAMP WITH TIME ZONE, reservation_expires_at TIMESTAMP WITH TIME ZONE, updated_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE booking_events (id UUID PRIMARY KEY, booking_id UUID, actor_user_id UUID, actor_role VARCHAR(20), from_status VARCHAR(30), to_status VARCHAR(30), note VARCHAR(1000), created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.execute("CREATE TABLE payment_attempts (id UUID PRIMARY KEY, booking_id UUID, provider VARCHAR(30), provider_payment_reference VARCHAR(160), idempotency_key VARCHAR(128), request_fingerprint CHAR(64), amount_paise BIGINT, currency CHAR(3), status VARCHAR(30), created_at TIMESTAMP WITH TIME ZONE DEFAULT now(), updated_at TIMESTAMP WITH TIME ZONE DEFAULT now(), UNIQUE (booking_id, idempotency_key))");
		jdbc.execute("CREATE TABLE payment_provider_events (id UUID PRIMARY KEY, provider VARCHAR(30), provider_event_id VARCHAR(160), payment_attempt_id UUID, payload_fingerprint CHAR(64), outcome VARCHAR(30), received_at TIMESTAMP WITH TIME ZONE DEFAULT now(), UNIQUE (provider, provider_event_id))");
		jdbc.execute("CREATE TABLE user_notifications (id UUID PRIMARY KEY, user_id UUID, event_key VARCHAR(200), event_type VARCHAR(60), title VARCHAR(140), message VARCHAR(500), booking_id UUID, payment_attempt_id UUID, created_at TIMESTAMP WITH TIME ZONE DEFAULT now(), read_at TIMESTAMP WITH TIME ZONE, UNIQUE (user_id, event_key))");
		jdbc.update("INSERT INTO bookings VALUES (?, 'CS901', ?, ?, 'AWAITING_PAYMENT', 6000, ?, ?, now())",
			BOOKING_ID, OWNER_ID, DRIVER_ID, Instant.now().plusSeconds(300), Instant.now().plusSeconds(300));
		provider = new MockPaymentProvider("test-only-mock-payment-secret-for-tests");
		service = new PaymentService(jdbc, provider, provider, new NotificationEventService(jdbc));
	}

	@Test
	void initiationIsIdempotentAndDoesNotConfirmOrCharge() {
		var created = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-001"));
		var replay = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-001"));
		assertEquals("INITIATED", created.status());
		assertEquals("SIMULATED_NO_MONEY_MOVED", created.mode());
		assertEquals("AWAITING_PAYMENT", created.bookingStatus());
		assertEquals(created.id(), replay.id());
		assertTrue(replay.replayed());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM payment_attempts", Integer.class));
		assertEquals("AWAITING_PAYMENT", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, BOOKING_ID));
		assertEquals("INITIATED", transactions.execute(status -> service.getForDriver(driver, created.id())).status());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_notifications WHERE user_id = ? AND event_type = 'PAYMENT_INITIATED'", Integer.class, DRIVER_ID));
	}

	@Test
	void validSignedCallbackConfirmsExactlyOnceAndReplaysIdempotently() {
		var payment = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-002"));
		var event = new ProviderPaymentEvent("evt-payment-002", payment.id(), payment.providerPaymentReference(), 6000, "INR", "CAPTURED");
		String signature = provider.sign(event);
		var result = transactions.execute(status -> service.applyProviderEvent(event, signature));
		var replay = transactions.execute(status -> service.applyProviderEvent(event, signature));
		assertEquals("CAPTURED", result.payment().status());
		assertEquals("CONFIRMED", result.payment().bookingStatus());
		assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, BOOKING_ID));
		assertTrue(replay.replayed());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE to_status = 'CONFIRMED'", Integer.class));
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM user_notifications WHERE event_type = 'PAYMENT_CAPTURED'", Integer.class));
	}

	@Test
	void concurrentDuplicateWebhooksConfirmAndNotifyOnlyOnce() throws Exception {
		var payment = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-race"));
		var event = new ProviderPaymentEvent("evt-payment-race", payment.id(), payment.providerPaymentReference(), 6000, "INR", "CAPTURED");
		String signature = provider.sign(event);
		var ready = new CountDownLatch(2);
		var begin = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> concurrentWebhook(event, signature, ready, begin));
			var second = executor.submit(() -> concurrentWebhook(event, signature, ready, begin));
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			begin.countDown();
			var firstResult = first.get(10, TimeUnit.SECONDS);
			var secondResult = second.get(10, TimeUnit.SECONDS);
			assertEquals(1, (firstResult.replayed() ? 1 : 0) + (secondResult.replayed() ? 1 : 0));
		}
		assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, BOOKING_ID));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM payment_provider_events WHERE provider_event_id = ?", Integer.class, event.eventId()));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE to_status = 'CONFIRMED'", Integer.class));
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM user_notifications WHERE event_type = 'PAYMENT_CAPTURED'", Integer.class));
	}

	@Test
	void forgedCallbackDoesNotChangePaymentOrBooking() {
		var payment = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-003"));
		var event = new ProviderPaymentEvent("evt-payment-forged", payment.id(), payment.providerPaymentReference(), 6000, "INR", "CAPTURED");
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.applyProviderEvent(event, "0".repeat(64))));
		assertEquals("INITIATED", jdbc.queryForObject("SELECT status FROM payment_attempts WHERE id = ?", String.class, payment.id()));
		assertEquals("AWAITING_PAYMENT", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, BOOKING_ID));
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM payment_provider_events", Integer.class));
	}

	@Test
	void signedCallbackStillMustMatchRecordedAmountAndFailedPaymentsStayUnconfirmed() {
		var payment = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-006"));
		var wrongAmount = new ProviderPaymentEvent("evt-wrong-amount", payment.id(), payment.providerPaymentReference(), 1, "INR", "CAPTURED");
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.applyProviderEvent(wrongAmount, provider.sign(wrongAmount))));
		assertEquals("INITIATED", jdbc.queryForObject("SELECT status FROM payment_attempts WHERE id = ?", String.class, payment.id()));

		var failed = new ProviderPaymentEvent("evt-payment-failed", payment.id(), payment.providerPaymentReference(), 6000, "INR", "FAILED");
		var result = transactions.execute(status -> service.applyProviderEvent(failed, provider.sign(failed)));
		assertEquals("FAILED", result.payment().status());
		assertEquals("AWAITING_PAYMENT", result.payment().bookingStatus());
		assertEquals("FAILED", transactions.execute(status -> service.getForDriver(driver, payment.id())).status());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_notifications WHERE user_id = ? AND event_type = 'PAYMENT_FAILED'", Integer.class, DRIVER_ID));
		var retry = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-retry"));
		assertEquals("INITIATED", retry.status());
	}

	@Test
	void paymentCannotStartBeforeOwnerApprovalOrAfterItsDeadline() {
		jdbc.update("UPDATE bookings SET status = 'PENDING_OWNER' WHERE id = ?", BOOKING_ID);
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-007")));
		jdbc.update("UPDATE bookings SET status = 'AWAITING_PAYMENT', payment_due_at = ? WHERE id = ?", Instant.now().minusSeconds(1), BOOKING_ID);
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-008")));
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM payment_attempts", Integer.class));
	}

	@Test
	void latePaymentSuccessExpiresReservationWithoutConfirming() {
		var payment = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-004"));
		jdbc.update("UPDATE bookings SET payment_due_at = ?, reservation_expires_at = ? WHERE id = ?",
			Instant.now().minusSeconds(1), Instant.now().minusSeconds(1), BOOKING_ID);
		var result = transactions.execute(status -> service.simulateSuccess(driver, payment.id()));
		assertEquals("LATE_SUCCESS", result.status());
		assertEquals("EXPIRED", result.bookingStatus());
		assertFalse("CONFIRMED".equals(result.bookingStatus()));
		assertTrue(jdbc.queryForObject("SELECT count(*) FROM booking_events WHERE to_status = 'EXPIRED'", Integer.class) > 0);
	}

	@Test
	void paymentAttemptCannotBeStartedByAnotherDriver() {
		var other = new ChargeSharePrincipal(UUID.randomUUID(), UUID.randomUUID(), "+919876500902", "DRIVER", List.of("DRIVER"));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.initiate(other, BOOKING_ID, "pay-idempotency-005")));
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM payment_attempts", Integer.class));
	}

	@Test
	void paymentStatusIsHiddenFromAnotherDriverAndProviderEventIdsCannotBeReused() {
		var payment = transactions.execute(status -> service.initiate(driver, BOOKING_ID, "pay-idempotency-009"));
		var other = new ChargeSharePrincipal(UUID.randomUUID(), UUID.randomUUID(), "+919876500902", "DRIVER", List.of("DRIVER"));
		ResponseStatusException access = assertThrows(ResponseStatusException.class,
				() -> transactions.execute(status -> service.getForDriver(other, payment.id())));
		assertEquals(404, access.getStatusCode().value());

		var first = new ProviderPaymentEvent("evt-payment-reused", payment.id(), payment.providerPaymentReference(), 6000, "INR", "FAILED");
		transactions.execute(status -> service.applyProviderEvent(first, provider.sign(first)));
		var changed = new ProviderPaymentEvent(first.eventId(), payment.id(), payment.providerPaymentReference(), 6000, "INR", "CAPTURED");
		ResponseStatusException conflict = assertThrows(ResponseStatusException.class,
				() -> transactions.execute(status -> service.applyProviderEvent(changed, provider.sign(changed))));
		assertEquals(409, conflict.getStatusCode().value());
		assertEquals("FAILED", jdbc.queryForObject("SELECT status FROM payment_attempts WHERE id = ?", String.class, payment.id()));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM payment_provider_events", Integer.class));
		assertEquals("AWAITING_PAYMENT", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, BOOKING_ID));
	}

	private PaymentDtos.ProviderEventResult concurrentWebhook(ProviderPaymentEvent event, String signature,
			CountDownLatch ready, CountDownLatch begin) throws Exception {
		ready.countDown();
		if (!begin.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Webhook race start timed out");
		return transactions.execute(status -> service.applyProviderEvent(event, signature));
	}
}
