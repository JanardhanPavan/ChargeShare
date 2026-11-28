package in.chargeshare.api.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;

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

class AccountLifecycleServiceTests {
	private static final AtomicInteger IDS = new AtomicInteger();
	private static final UUID USER = UUID.randomUUID();
	private JdbcTemplate jdbc;
	private TransactionTemplate transactions;
	private AccountLifecycleService service;
	private final ChargeSharePrincipal principal = new ChargeSharePrincipal(USER, UUID.randomUUID(), "+919876543210", "Person", List.of("DRIVER"));

	@BeforeEach
	void setUp() {
		var source = new JdbcDataSource();
		source.setURL("jdbc:h2:mem:account_lifecycle_" + IDS.incrementAndGet() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
		jdbc = new JdbcTemplate(source);
		transactions = new TransactionTemplate(new DataSourceTransactionManager(source));
		jdbc.execute("CREATE TABLE app_users (id UUID PRIMARY KEY, phone_e164 VARCHAR(16), display_name VARCHAR(120), phone_verified_at TIMESTAMP WITH TIME ZONE, deleted_at TIMESTAMP WITH TIME ZONE, updated_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE user_sessions (id UUID PRIMARY KEY, user_id UUID, revoked_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE user_refresh_tokens (id UUID PRIMARY KEY, session_id UUID, revoked_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE otp_challenges (phone_e164 VARCHAR(16))");
		jdbc.execute("CREATE TABLE bookings (id UUID PRIMARY KEY, driver_user_id UUID, owner_user_id UUID, status VARCHAR(30), reservation_expires_at TIMESTAMP WITH TIME ZONE, user_vehicle_id UUID)");
		jdbc.execute("CREATE TABLE charger_listings (owner_user_id UUID, listing_status VARCHAR(20), verification_status VARCHAR(20), title VARCHAR(120), manual_charger_description VARCHAR(300), address_private VARCHAR(300), exact_latitude DOUBLE PRECISION, exact_longitude DOUBLE PRECISION, approximate_latitude DOUBLE PRECISION, approximate_longitude DOUBLE PRECISION, updated_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE user_vehicles (id UUID PRIMARY KEY, user_id UUID, label VARCHAR(80))");
		jdbc.execute("CREATE TABLE booking_events (actor_user_id UUID, note VARCHAR(1000))");
		jdbc.execute("CREATE TABLE booking_reviews (reviewer_user_id UUID, comment VARCHAR(1000))");
		jdbc.execute("CREATE TABLE support_tickets (id UUID PRIMARY KEY, opened_by_user_id UUID, status VARCHAR(20), subject VARCHAR(160), assigned_to_user_id UUID, resolved_at TIMESTAMP WITH TIME ZONE, updated_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE support_ticket_messages (id UUID, ticket_id UUID, author_user_id UUID, author_role VARCHAR(20), message VARCHAR(5000))");
		jdbc.execute("CREATE TABLE support_ticket_events (id UUID, ticket_id UUID, actor_user_id UUID, actor_role VARCHAR(20), from_status VARCHAR(20), to_status VARCHAR(20), note VARCHAR(1000))");
		jdbc.execute("CREATE TABLE user_roles (user_id UUID, role VARCHAR(20))");
		jdbc.update("INSERT INTO app_users VALUES (?, '+919876543210', 'Person', now(), NULL, now())", USER);
		service = new AccountLifecycleService(jdbc);
	}

	@Test
	void activeBookingBlocksDeletionWithoutRevokingSessionOrChangingIdentity() {
		jdbc.update("INSERT INTO user_sessions VALUES (?, ?, NULL)", UUID.randomUUID(), USER);
		jdbc.update("INSERT INTO bookings VALUES (?, ?, ?, 'CONFIRMED', ?, NULL)", UUID.randomUUID(), USER, UUID.randomUUID(), Instant.now().plusSeconds(60));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> { service.deleteAccount(principal); return null; }));
		assertEquals("+919876543210", jdbc.queryForObject("SELECT phone_e164 FROM app_users WHERE id = ?", String.class, USER));
		assertNull(jdbc.queryForObject("SELECT revoked_at FROM user_sessions WHERE user_id = ?", java.sql.Timestamp.class, USER));
	}

	@Test
	void deletionRevokesSessionsAndRemovesDirectProfileIdentifiers() {
		UUID session = UUID.randomUUID();
		jdbc.update("INSERT INTO user_sessions VALUES (?, ?, NULL)", session, USER);
		jdbc.update("INSERT INTO otp_challenges VALUES ('+919876543210')");
		transactions.execute(status -> { service.deleteAccount(principal); return null; });
		assertNull(jdbc.queryForObject("SELECT phone_e164 FROM app_users WHERE id = ?", String.class, USER));
		assertNull(jdbc.queryForObject("SELECT display_name FROM app_users WHERE id = ?", String.class, USER));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_sessions WHERE user_id = ? AND revoked_at IS NOT NULL", Integer.class, USER));
		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM otp_challenges", Integer.class));
	}
}
