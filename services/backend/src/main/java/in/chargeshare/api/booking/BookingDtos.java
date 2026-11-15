package in.chargeshare.api.booking;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public final class BookingDtos {
	private BookingDtos() {}

	public record CreateBookingRequest(@NotNull UUID listingId, @NotNull UUID userVehicleId,
			@NotNull @Future Instant startAt, @NotNull @Future Instant endAt) {}
	public record OwnerDecisionRequest(@NotBlank @Pattern(regexp = "(?i)ACCEPT|REJECT") String decision,
			@NotBlank @Size(max = 1000) String note) {}
	public record SessionConfirmationRequest(@NotBlank @Pattern(regexp = "(?i)ARRIVE|START|COMPLETE") String action) {}
	public record CreateReviewRequest(@Min(1) @Max(5) int rating, @Size(max = 1000) String comment) {}
	public record ReviewResponse(UUID id, UUID bookingId, UUID listingId, int rating, String comment, Instant createdAt) {}
	public record ReviewCreateResult(ReviewResponse review, boolean replayed) {}
	public record BookingResponse(UUID id, String reference, UUID listingId, String listingTitle,
			Instant startAt, Instant endAt, String status, long quotedHourlyPricePaise,
			long quotedTotalPaise, Instant reservationExpiresAt, Instant paymentDueAt, Instant createdAt,
			String accessAddress, boolean driverArrived, boolean ownerArrived, boolean driverCompleted, boolean ownerCompleted,
			boolean driverReviewSubmitted) {}
	public record BookingEventResponse(UUID id, String actorRole, String fromStatus, String toStatus,
			String note, Instant createdAt) {}
	public record CreateBookingResult(BookingResponse booking, boolean replayed) {}
}
