package in.chargeshare.api.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import in.chargeshare.api.support.SupportDtos.*;

class SupportServiceTests {
	private static final AtomicInteger DB_IDS = new AtomicInteger();
	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000c01");
	private static final UUID STAFF_ID = UUID.fromString("00000000-0000-0000-0000-000000000c02");
	private JdbcTemplate jdbc;
	private TransactionTemplate transactions;
	private SupportService service;
	private final ChargeSharePrincipal user = principal(USER_ID, "DRIVER");
	private final ChargeSharePrincipal staff = principal(STAFF_ID, "SUPPORT");

	@BeforeEach
	void setUp() {
		var source = new JdbcDataSource();
		source.setURL("jdbc:h2:mem:support_test_" + DB_IDS.incrementAndGet() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
		jdbc = new JdbcTemplate(source);
		transactions = new TransactionTemplate(new DataSourceTransactionManager(source));
		jdbc.execute("CREATE TABLE bookings (id UUID PRIMARY KEY, driver_user_id UUID, owner_user_id UUID)");
		jdbc.execute("CREATE TABLE app_users (id UUID PRIMARY KEY, deleted_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE support_tickets (id UUID PRIMARY KEY, booking_id UUID, opened_by_user_id UUID, subject VARCHAR(160), category VARCHAR(30), status VARCHAR(20), assigned_to_user_id UUID, created_at TIMESTAMP WITH TIME ZONE DEFAULT now(), updated_at TIMESTAMP WITH TIME ZONE DEFAULT now(), resolved_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE support_ticket_messages (id UUID PRIMARY KEY, ticket_id UUID, author_user_id UUID, author_role VARCHAR(20), message VARCHAR(5000), created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.execute("CREATE TABLE support_ticket_events (id UUID PRIMARY KEY, ticket_id UUID, actor_user_id UUID, actor_role VARCHAR(20), from_status VARCHAR(20), to_status VARCHAR(20), note VARCHAR(1000), created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.update("INSERT INTO app_users (id) VALUES (?)", USER_ID);
		jdbc.update("INSERT INTO app_users (id) VALUES (?)", STAFF_ID);
		service = new SupportService(jdbc);
	}

	@Test
	void opensTicketWithInitialMessageAndAuditedEvent() {
		var ticket = transactions.execute(status -> service.create(user,
				new CreateTicketRequest(null, "OTHER", " Charger issue ", " It will not start. ")));
		assertEquals("OPEN", ticket.ticket().status());
		assertEquals("Charger issue", ticket.ticket().subject());
		assertEquals("It will not start.", ticket.messages().getFirst().message());
		assertEquals("OPEN", ticket.events().getFirst().toStatus());
		assertEquals(1, service.mine(user).size());
	}

	@Test
	void staffReplyMovesTicketToReviewAndResolutionCanBeReopenedByUser() {
		var created = transactions.execute(status -> service.create(user,
				new CreateTicketRequest(null, "SAFETY", "Safety concern", "The cable is damaged.")));
		UUID id = created.ticket().id();
		assertEquals("IN_REVIEW", transactions.execute(status -> service.addStaffMessage(staff, id,
				new MessageRequest("We are investigating."))).ticket().status());
		assertEquals("RESOLVED", transactions.execute(status -> service.updateStatus(staff, id,
				new StatusRequest("RESOLVED", "Listing paused and owner contacted."))).ticket().status());
		var reopened = transactions.execute(status -> service.addUserMessage(user, id, new MessageRequest("It is still unsafe.")));
		assertEquals("OPEN", reopened.ticket().status());
		assertEquals(5, reopened.events().size());
		assertTrue(reopened.ticket().resolvedAt() == null);
	}

	@Test
	void bookingLinkAndTicketReadsAreRestrictedToTheOpenerAndStaff() {
		UUID bookingId = UUID.randomUUID();
		jdbc.update("INSERT INTO bookings (id, driver_user_id, owner_user_id) VALUES (?, ?, ?)", bookingId, USER_ID, STAFF_ID);
		assertThrows(ResponseStatusException.class, () -> service.create(principal(UUID.randomUUID(), "DRIVER"),
				new CreateTicketRequest(bookingId, "BOOKING", "Wrong booking", "Details")));
		UUID ticketId = transactions.execute(status -> service.create(user,
				new CreateTicketRequest(bookingId, "BOOKING", "Booking access", "Cannot open gate"))).ticket().id();
		assertThrows(ResponseStatusException.class, () -> service.detail(principal(UUID.randomUUID(), "DRIVER"), ticketId));
		assertEquals(ticketId, service.detail(staff, ticketId).ticket().id());
		assertThrows(ResponseStatusException.class, () -> service.queue(user));
		assertEquals(1, service.queue(staff).size());
	}

	@Test
	void invalidStatusTransitionsAndMessagesOnClosedTicketAreRejected() {
		var created = transactions.execute(status -> service.create(user,
				new CreateTicketRequest(null, "OTHER", "Request", "Please help.")));
		UUID id = created.ticket().id();
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.updateStatus(staff, id,
				new StatusRequest("CLOSED", "Cannot close without resolution."))));
		transactions.execute(status -> service.updateStatus(staff, id, new StatusRequest("RESOLVED", "Issue fixed.")));
		transactions.execute(status -> service.updateStatus(staff, id, new StatusRequest("CLOSED", "No further action.")));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> service.addStaffMessage(staff, id,
				new MessageRequest("This reply is blocked."))));
		assertEquals("OPEN", transactions.execute(status -> service.addUserMessage(user, id,
				new MessageRequest("Reopening this case."))).ticket().status());
	}

	private static ChargeSharePrincipal principal(UUID id, String role) {
		return new ChargeSharePrincipal(id, UUID.randomUUID(), "+919876500001", "Support test", List.of(role));
	}
}
