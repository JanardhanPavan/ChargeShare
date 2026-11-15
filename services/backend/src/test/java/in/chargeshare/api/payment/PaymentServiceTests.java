package in.chargeshare.api.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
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
		jdbc.update("INSERT INTO bookings VALUES (?, 'CS901', ?, ?, 'AWAITING_PAYMENT', 6000, ?, ?, now())",
			BOOKING_ID, OWNER_ID, DRIVER_ID, Instant.now().plusSeconds(300), Instant.now().plusSeconds(300));
		provider = new MockPaymentProvider("test-only-mock-payment-secret-for-tests");
		service = new PaymentService(jdbc, provider, provider);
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
}
