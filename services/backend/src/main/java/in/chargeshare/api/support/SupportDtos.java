package in.chargeshare.api.support;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class SupportDtos {
	private SupportDtos() {}

	public record CreateTicketRequest(UUID bookingId,
			@NotBlank @Pattern(regexp = "(?i)BOOKING|CHARGER_ACCESS|SAFETY|PAYMENT|OTHER") String category,
			@NotBlank @Size(max = 160) String subject, @NotBlank @Size(max = 5000) String message) {}
	public record MessageRequest(@NotBlank @Size(max = 5000) String message) {}
	public record StatusRequest(@NotNull @Pattern(regexp = "(?i)IN_REVIEW|RESOLVED|CLOSED|OPEN") String status,
			@NotBlank @Size(max = 1000) String note) {}
	public record TicketSummary(UUID id, UUID bookingId, String category, String subject, String status,
		Instant createdAt, Instant updatedAt, Instant resolvedAt) {}
	public record TicketMessage(UUID id, UUID authorUserId, String authorRole, String message, Instant createdAt) {}
	public record TicketEvent(UUID id, UUID actorUserId, String actorRole, String fromStatus, String toStatus,
		String note, Instant createdAt) {}
	public record TicketDetail(TicketSummary ticket, List<TicketMessage> messages, List<TicketEvent> events) {}
	public record CreateTicketResult(TicketDetail ticket, boolean replayed) {}
}
