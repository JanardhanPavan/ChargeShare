package in.chargeshare.api.notification;

import java.time.Instant;
import java.util.UUID;

public final class NotificationDtos {
	private NotificationDtos() {}

	public record NotificationResponse(UUID id, String eventType, String title, String message,
			UUID bookingId, UUID paymentAttemptId, Instant createdAt, Instant readAt) {}
}
