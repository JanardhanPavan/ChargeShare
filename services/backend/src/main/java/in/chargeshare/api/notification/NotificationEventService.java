package in.chargeshare.api.notification;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class NotificationEventService {
	private final JdbcTemplate jdbc;

	public NotificationEventService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	public void publish(UUID userId, String eventKey, String eventType, String title, String message,
			UUID bookingId, UUID paymentAttemptId) {
		Integer existing = jdbc.queryForObject("SELECT count(*) FROM user_notifications WHERE user_id = ? AND event_key = ?",
			Integer.class, userId, eventKey);
		if (existing != null && existing > 0) return;
		jdbc.update("""
			INSERT INTO user_notifications (id, user_id, event_key, event_type, title, message, booking_id, payment_attempt_id)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?)
			""", UUID.randomUUID(), userId, eventKey, eventType, title, message, bookingId, paymentAttemptId);
	}
}
