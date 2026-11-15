package in.chargeshare.api.payment;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class PaymentDtos {
	private PaymentDtos() {}

	public record PaymentResponse(UUID id, UUID bookingId, String provider, String mode,
		String providerPaymentReference, long amountPaise, String currency, String status,
		String checkoutLabel, Instant createdAt, String bookingStatus, boolean replayed) {}

	public record ProviderPaymentEvent(@NotBlank @Size(max = 160) String eventId,
		@NotNull UUID paymentAttemptId, @NotBlank @Size(max = 160) String providerPaymentReference,
		@PositiveOrZero long amountPaise, @NotBlank @Pattern(regexp = "INR") String currency,
		@NotBlank @Pattern(regexp = "CAPTURED|FAILED") String outcome) {}

	public record ProviderEventResult(PaymentResponse payment, boolean replayed) {}
}
