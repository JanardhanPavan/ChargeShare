package in.chargeshare.api.support;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.support.SupportDtos.*;

@Service
public class SupportService {
	private final JdbcTemplate jdbc;

	public SupportService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	@Transactional
	public TicketDetail create(ChargeSharePrincipal user, CreateTicketRequest request) {
		if (user == null || user.userId() == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		requireActiveAccount(user.userId());
		if (request.bookingId() != null) {
			Boolean participant = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM bookings WHERE id = ? AND (driver_user_id = ? OR owner_user_id = ?))",
					Boolean.class, request.bookingId(), user.userId(), user.userId());
			if (!Boolean.TRUE.equals(participant)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
		}
		String category = request.category().toUpperCase(Locale.ROOT);
		if (!List.of("BOOKING", "CHARGER_ACCESS", "SAFETY", "PAYMENT", "OTHER").contains(category)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported support category");
		}
		String subject = request.subject().trim();
		String message = request.message().trim();
		if (subject.isEmpty() || message.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Subject and message are required");
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO support_tickets (id, booking_id, opened_by_user_id, subject, category, status) VALUES (?, ?, ?, ?, ?, 'OPEN')",
				id, request.bookingId(), user.userId(), subject, category);
		String role = actorRole(user, false);
		jdbc.update("INSERT INTO support_ticket_messages (id, ticket_id, author_user_id, author_role, message) VALUES (?, ?, ?, ?, ?)",
				UUID.randomUUID(), id, user.userId(), role, message);
		appendEvent(id, user.userId(), role, null, "OPEN", "Support ticket opened");
		return detailFor(user, id, false);
	}

	public List<TicketSummary> mine(ChargeSharePrincipal user) {
		return jdbc.query("SELECT id FROM support_tickets WHERE opened_by_user_id = ? ORDER BY updated_at DESC, id",
				(rs, row) -> rs.getObject("id", UUID.class), user.userId()).stream().map(this::summary).toList();
	}

	public TicketDetail detail(ChargeSharePrincipal user, UUID ticketId) { return detailFor(user, ticketId, true); }

	@Transactional
	public TicketDetail addUserMessage(ChargeSharePrincipal user, UUID ticketId, MessageRequest request) {
		requireActiveAccount(user.userId());
		var row = lockTicket(ticketId);
		if (!row.openedBy().equals(user.userId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Support ticket not found");
		String message = request.message().trim();
		if (message.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message is required");
		if ("RESOLVED".equals(row.status()) || "CLOSED".equals(row.status())) {
			setStatus(ticketId, row.status(), "OPEN", user.userId(), actorRole(user, false), "Ticket reopened by user message");
		}
		jdbc.update("INSERT INTO support_ticket_messages (id, ticket_id, author_user_id, author_role, message) VALUES (?, ?, ?, ?, ?)",
				UUID.randomUUID(), ticketId, user.userId(), actorRole(user, false), message);
		jdbc.update("UPDATE support_tickets SET updated_at = now() WHERE id = ?", ticketId);
		return detailFor(user, ticketId, false);
	}

	public List<TicketSummary> queue(ChargeSharePrincipal staff) {
		requireStaff(staff);
		return jdbc.query("SELECT id FROM support_tickets WHERE status IN ('OPEN','IN_REVIEW') ORDER BY CASE status WHEN 'OPEN' THEN 0 ELSE 1 END, created_at, id LIMIT 100",
				(rs, row) -> rs.getObject("id", UUID.class)).stream().map(this::summary).toList();
	}

	@Transactional
	public TicketDetail addStaffMessage(ChargeSharePrincipal staff, UUID ticketId, MessageRequest request) {
		requireStaff(staff);
		var row = lockTicket(ticketId);
		if ("CLOSED".equals(row.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Closed tickets cannot receive staff messages");
		String message = request.message().trim();
		if (message.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message is required");
		String role = actorRole(staff, true);
		jdbc.update("INSERT INTO support_ticket_messages (id, ticket_id, author_user_id, author_role, message) VALUES (?, ?, ?, ?, ?)",
				UUID.randomUUID(), ticketId, staff.userId(), role, message);
		if ("OPEN".equals(row.status())) setStatus(ticketId, "OPEN", "IN_REVIEW", staff.userId(), role, "Staff replied; ticket moved to review");
		jdbc.update("UPDATE support_tickets SET assigned_to_user_id = ?, updated_at = now() WHERE id = ?", staff.userId(), ticketId);
		if (!staff.userId().equals(row.assignedTo())) {
			appendEvent(ticketId, staff.userId(), role, row.status(), row.status(), "Ticket assigned to support staff member");
		}
		return detailFor(staff, ticketId, false);
	}

	@Transactional
	public TicketDetail updateStatus(ChargeSharePrincipal staff, UUID ticketId, StatusRequest request) {
		requireStaff(staff);
		var row = lockTicket(ticketId);
		String next = request.status().toUpperCase(Locale.ROOT);
		if (!List.of("OPEN", "IN_REVIEW", "RESOLVED", "CLOSED").contains(next)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported ticket status");
		boolean valid = switch (row.status()) {
			case "OPEN" -> "IN_REVIEW".equals(next) || "RESOLVED".equals(next);
			case "IN_REVIEW" -> "OPEN".equals(next) || "RESOLVED".equals(next);
			case "RESOLVED" -> "CLOSED".equals(next) || "OPEN".equals(next);
			case "CLOSED" -> "OPEN".equals(next);
			default -> false;
		};
		if (!valid) {
			if (row.status().equals(next)) return detailFor(staff, ticketId, false);
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid support ticket status transition");
		}
		setStatus(ticketId, row.status(), next, staff.userId(), actorRole(staff, true), request.note().trim());
		return detailFor(staff, ticketId, false);
	}

	private TicketDetail detailFor(ChargeSharePrincipal user, UUID ticketId, boolean enforceAccess) {
		var found = jdbc.query("SELECT opened_by_user_id FROM support_tickets WHERE id = ?", (rs, row) -> rs.getObject("opened_by_user_id", UUID.class), ticketId);
		if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Support ticket not found");
		if (enforceAccess && !found.getFirst().equals(user.userId()) && !isStaff(user)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Support ticket not found");
		}
		TicketSummary ticket = summary(ticketId);
		List<TicketMessage> messages = jdbc.query("SELECT id, author_user_id, author_role, message, created_at FROM support_ticket_messages WHERE ticket_id = ? ORDER BY created_at, id",
				(rs, row) -> new TicketMessage(rs.getObject("id", UUID.class), rs.getObject("author_user_id", UUID.class),
					rs.getString("author_role"), rs.getString("message"), rs.getTimestamp("created_at").toInstant()), ticketId);
		List<TicketEvent> events = jdbc.query("SELECT id, actor_user_id, actor_role, from_status, to_status, note, created_at FROM support_ticket_events WHERE ticket_id = ? ORDER BY created_at, id",
				(rs, row) -> new TicketEvent(rs.getObject("id", UUID.class), rs.getObject("actor_user_id", UUID.class),
					rs.getString("actor_role"), rs.getString("from_status"), rs.getString("to_status"), rs.getString("note"),
					rs.getTimestamp("created_at").toInstant()), ticketId);
		return new TicketDetail(ticket, messages, events);
	}

	private TicketSummary summary(UUID ticketId) {
		return jdbc.queryForObject("SELECT id, booking_id, category, subject, status, created_at, updated_at, resolved_at FROM support_tickets WHERE id = ?",
				(rs, row) -> new TicketSummary(rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
					rs.getString("category"), rs.getString("subject"), rs.getString("status"), rs.getTimestamp("created_at").toInstant(),
					rs.getTimestamp("updated_at").toInstant(), instant(rs.getTimestamp("resolved_at"))), ticketId);
	}

	private TicketRow lockTicket(UUID id) {
		var found = jdbc.query("SELECT opened_by_user_id, status, assigned_to_user_id FROM support_tickets WHERE id = ? FOR UPDATE",
				(rs, row) -> new TicketRow(rs.getObject("opened_by_user_id", UUID.class), rs.getString("status"),
					rs.getObject("assigned_to_user_id", UUID.class)), id);
		if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Support ticket not found");
		return found.getFirst();
	}

	private void setStatus(UUID id, String from, String to, UUID actorId, String role, String note) {
		jdbc.update("UPDATE support_tickets SET status = ?, updated_at = now(), resolved_at = CASE WHEN ? = 'RESOLVED' THEN now() WHEN ? = 'OPEN' THEN NULL ELSE resolved_at END WHERE id = ?",
				to, to, to, id);
		appendEvent(id, actorId, role, from, to, note);
	}

	private void appendEvent(UUID ticketId, UUID actorId, String role, String from, String to, String note) {
		jdbc.update("INSERT INTO support_ticket_events (id, ticket_id, actor_user_id, actor_role, from_status, to_status, note) VALUES (?, ?, ?, ?, ?, ?, ?)",
				UUID.randomUUID(), ticketId, actorId, role, from, to, note);
	}

	private static String actorRole(ChargeSharePrincipal principal, boolean staffRequired) {
		if (isStaff(principal)) return principal.roles().contains("ADMIN") ? "ADMIN" : "SUPPORT";
		if (principal.roles() != null && principal.roles().contains("OWNER")) return "OWNER";
		if (staffRequired) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Support staff role required");
		return "DRIVER";
	}
	private static boolean isStaff(ChargeSharePrincipal principal) {
		return principal != null && principal.roles() != null && (principal.roles().contains("ADMIN") || principal.roles().contains("SUPPORT"));
	}
	private void requireActiveAccount(UUID userId) {
		var active = jdbc.query("SELECT id FROM app_users WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
				(rs, row) -> rs.getObject("id", UUID.class), userId);
		if (active.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
	}
	private static void requireStaff(ChargeSharePrincipal principal) {
		if (!isStaff(principal)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Support staff role required");
	}
	private static Instant instant(Timestamp value) { return value == null ? null : value.toInstant(); }
	private record TicketRow(UUID openedBy, String status, UUID assignedTo) {}
}
