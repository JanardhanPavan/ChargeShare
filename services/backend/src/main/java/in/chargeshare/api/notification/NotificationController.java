package in.chargeshare.api.notification;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.notification.NotificationDtos.NotificationResponse;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/v1/me/notifications")
public class NotificationController {
	private final JdbcTemplate jdbc;

	public NotificationController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	@GetMapping
	public List<NotificationResponse> inbox(@AuthenticationPrincipal ChargeSharePrincipal user) {
		return jdbc.query("""
			SELECT id, event_type, title, message, booking_id, payment_attempt_id, created_at, read_at
			FROM user_notifications WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT 50
			""", (rs, row) -> new NotificationResponse(rs.getObject("id", UUID.class), rs.getString("event_type"),
				rs.getString("title"), rs.getString("message"), rs.getObject("booking_id", UUID.class),
				rs.getObject("payment_attempt_id", UUID.class), rs.getTimestamp("created_at").toInstant(),
				rs.getTimestamp("read_at") == null ? null : rs.getTimestamp("read_at").toInstant()), user.userId());
	}

	@PostMapping("/{id}/read")
	public ResponseEntity<Void> markRead(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id) {
		int updated = jdbc.update("UPDATE user_notifications SET read_at = COALESCE(read_at, now()) WHERE id = ? AND user_id = ?",
			id, user.userId());
		if (updated != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found");
		return ResponseEntity.noContent().build();
	}
}
