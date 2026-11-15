package in.chargeshare.api.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
	private AuthDtos() {}

	public record StartOtpRequest(
			@NotBlank @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$") String phoneE164) {}

	public record OtpChallengeResponse(UUID challengeId, Instant expiresAt, String developmentCode, String notice) {}

	public record VerifyOtpRequest(@NotNull UUID challengeId, @NotBlank @Pattern(regexp = "^[0-9]{6}$") String code) {}

	public record ProfileResponse(UUID id, String phoneE164, String displayName, Instant phoneVerifiedAt, java.util.List<String> roles) {}

	public record UpdateProfileRequest(@NotBlank @Size(max = 120) String displayName) {}

	public record SessionResponse(String accessToken, String tokenType, Instant expiresAt, ProfileResponse profile) {}

	public record VehicleResponse(UUID id, UUID vehicleModelYearId, Integer modelYear, String catalogueStatus,
			String manufacturer, String model, String variant, String label, Instant createdAt) {}

	public record AddVehicleRequest(@NotNull UUID vehicleModelYearId, @Size(max = 80) String label) {}
}
