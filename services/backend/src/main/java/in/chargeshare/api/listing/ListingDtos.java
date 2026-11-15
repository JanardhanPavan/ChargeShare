package in.chargeshare.api.listing;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class ListingDtos {
	private ListingDtos() {}

	public record CreateListingRequest(
			@NotBlank @Size(max = 120) String title,
			UUID chargerModelId,
			@Size(max = 300) String manualChargerDescription,
			@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
			@NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
			@NotBlank @Size(max = 1000) String privateAddress,
			@PositiveOrZero Long pricePerHourPaise,
			@NotNull Boolean physicalChargerConfirmed,
			@NotNull Boolean safetyRequirementsAcknowledged) {}

	public record ListingResponse(UUID id, UUID chargerModelId, String manualChargerDescription,
			String title, String verificationStatus, String listingStatus, long pricePerHourPaise,
			double approximateLatitude, double approximateLongitude, Instant createdAt) {}

	public record AddAvailabilityRequest(@NotNull @Future Instant startAt, @NotNull @Future Instant endAt,
			@PositiveOrZero Integer minimumDurationMinutes, @PositiveOrZero Integer maximumDurationMinutes,
			@PositiveOrZero Integer durationStepMinutes) {}

	public record AvailabilityResponse(UUID id, Instant startAt, Instant endAt, int minimumDurationMinutes,
			int maximumDurationMinutes, int durationStepMinutes) {}
}
