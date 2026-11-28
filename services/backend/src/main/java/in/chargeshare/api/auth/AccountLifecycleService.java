package in.chargeshare.api.auth;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountLifecycleService {
	private final JdbcTemplate jdbc;

	public AccountLifecycleService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	@Transactional
	public void deleteAccount(ChargeSharePrincipal user) {
		if (user.roles() != null && (user.roles().contains("ADMIN") || user.roles().contains("SUPPORT"))) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Staff accounts must be offboarded through staff administration");
		}
		var account = jdbc.query("SELECT phone_e164 FROM app_users WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
				(rs, row) -> rs.getString("phone_e164"), user.userId());
		if (account.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
		String phone = account.getFirst();
		Integer activeBookings = jdbc.queryForObject("""
				SELECT count(*) FROM bookings
				WHERE (driver_user_id = ? OR owner_user_id = ?)
				  AND ((status IN ('PENDING_OWNER', 'AWAITING_PAYMENT') AND reservation_expires_at > now())
				       OR status IN ('CONFIRMED', 'ARRIVED', 'IN_PROGRESS', 'REFUND_PENDING', 'DISPUTED'))
				""", Integer.class, user.userId(), user.userId());
		if (activeBookings != null && activeBookings > 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Resolve active bookings, payment reconciliation, and disputes before deleting this account");
		}

		jdbc.update("DELETE FROM otp_challenges WHERE phone_e164 = ?", phone);
		jdbc.update("UPDATE user_sessions SET revoked_at = COALESCE(revoked_at, now()) WHERE user_id = ?", user.userId());
		jdbc.update("UPDATE user_refresh_tokens SET revoked_at = COALESCE(revoked_at, now()) WHERE session_id IN (SELECT id FROM user_sessions WHERE user_id = ?)", user.userId());

		jdbc.update("UPDATE charger_listings SET listing_status = 'DEACTIVATED', " +
				"verification_status = CASE WHEN verification_status = 'PENDING_REVIEW' THEN 'REJECTED' ELSE verification_status END, " +
				"title = 'Deleted owner listing', manual_charger_description = NULL, address_private = NULL, " +
				"exact_latitude = NULL, exact_longitude = NULL, approximate_latitude = NULL, approximate_longitude = NULL, updated_at = now() " +
				"WHERE owner_user_id = ?", user.userId());
		jdbc.update("UPDATE user_vehicles SET label = NULL WHERE user_id = ?", user.userId());
		jdbc.update("DELETE FROM user_vehicles uv WHERE uv.user_id = ? AND NOT EXISTS " +
				"(SELECT 1 FROM bookings b WHERE b.user_vehicle_id = uv.id)", user.userId());
		jdbc.update("UPDATE booking_events SET actor_user_id = NULL, note = '[redacted per account deletion]' WHERE actor_user_id = ?", user.userId());
		jdbc.update("UPDATE booking_reviews SET reviewer_user_id = NULL, comment = NULL WHERE reviewer_user_id = ?", user.userId());
		redactSupportData(user.userId());
		jdbc.update("DELETE FROM user_roles WHERE user_id = ?", user.userId());
		jdbc.update("UPDATE app_users SET phone_e164 = NULL, display_name = NULL, phone_verified_at = NULL, deleted_at = now(), updated_at = now() WHERE id = ?",
				user.userId());
	}

	private void redactSupportData(UUID userId) {
		List<Ticket> tickets = jdbc.query("SELECT id, status FROM support_tickets WHERE opened_by_user_id = ? FOR UPDATE",
				(rs, row) -> new Ticket(rs.getObject("id", UUID.class), rs.getString("status")), userId);
		jdbc.update("UPDATE support_ticket_messages SET author_user_id = NULL, author_role = 'SYSTEM', message = '[redacted per account deletion]' WHERE author_user_id = ?", userId);
		jdbc.update("UPDATE support_ticket_events SET actor_user_id = NULL, actor_role = 'SYSTEM', note = '[redacted per account deletion]' WHERE actor_user_id = ?", userId);
		for (Ticket ticket : tickets) {
			jdbc.update("UPDATE support_tickets SET opened_by_user_id = NULL, subject = 'Deleted account support request', " +
					"status = 'CLOSED', assigned_to_user_id = NULL, resolved_at = COALESCE(resolved_at, now()), updated_at = now() WHERE id = ?", ticket.id());
			if (!"CLOSED".equals(ticket.status())) {
				jdbc.update("INSERT INTO support_ticket_events (id, ticket_id, actor_user_id, actor_role, from_status, to_status, note) " +
						"VALUES (?, ?, NULL, 'SYSTEM', ?, 'CLOSED', 'Ticket closed during account deletion')",
						UUID.randomUUID(), ticket.id(), ticket.status());
				jdbc.update("INSERT INTO support_ticket_messages (id, ticket_id, author_user_id, author_role, message) " +
						"VALUES (?, ?, NULL, 'SYSTEM', 'This support request was closed when its account was deleted.')",
						UUID.randomUUID(), ticket.id());
			}
		}
	}

	private record Ticket(UUID id, String status) {}
}
