package in.chargeshare.api.auth;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

public final class AuthDtos {
	private AuthDtos() {}

	public record StartOtpRequest(
			@NotBlank @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$") String phoneE164) {}

	public record OtpChallengeResponse(UUID challengeId, Instant expiresAt, String developmentCode, String notice) {}

	public record VerifyOtpRequest(@NotNull UUID challengeId, @NotBlank @Pattern(regexp = "^[0-9]{6}$") String code) {}

	public record ProfileResponse(UUID id, String phoneE164, String displayName, Instant phoneVerifiedAt, java.util.List<String> roles) {}

	public record UpdateProfileRequest(@NotBlank @Size(max = 120) String displayName) {}

	public record SessionResponse(String accessToken, String tokenType, Instant expiresAt,
			String refreshToken, Instant refreshExpiresAt, ProfileResponse profile) {}

	public record RefreshSessionRequest(@NotBlank @Size(max = 200) String refreshToken) {}

	public record RefreshSessionResponse(String accessToken, String tokenType, Instant expiresAt,
			String refreshToken, Instant refreshExpiresAt) {}

	public record VehicleResponse(UUID id, UUID vehicleModelYearId, Integer modelYear, String catalogueStatus,
			String manufacturer, String model, String variant, String label, Instant createdAt,
			String vehicleCategory, String chargerConnectorType, BigDecimal maximumAcChargingKw,
			BigDecimal maximumDcChargingKw, String chargingNotes) {}

	public record AddVehicleRequest(@NotNull UUID vehicleModelYearId, @Size(max = 80) String label) {}

	public record AddManualVehicleRequest(
			@NotBlank @Size(max = 120) String manufacturer,
			@NotBlank @Size(max = 120) String model,
			@NotBlank @Pattern(regexp = "TWO_WHEELER|THREE_WHEELER|FOUR_WHEELER") String vehicleCategory,
			@NotBlank @Size(max = 80) String chargerConnectorType,
			@DecimalMin("0.1") @DecimalMax("250.0") BigDecimal maximumAcChargingKw,
			@DecimalMin("0.1") @DecimalMax("500.0") BigDecimal maximumDcChargingKw,
			@Size(max = 1000) String chargingNotes,
			@Size(max = 80) String label) {}
}
