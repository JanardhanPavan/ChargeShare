package in.chargeshare.api.auth;

import jakarta.validation.Valid;

import org.springframework.context.annotation.Profile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import in.chargeshare.api.auth.AuthDtos.OtpChallengeResponse;
import in.chargeshare.api.auth.AuthDtos.StartOtpRequest;
import in.chargeshare.api.auth.AuthDtos.VerifyOtpRequest;
import in.chargeshare.api.auth.AuthDtos.SessionResponse;

@Profile({"dev", "test"})
@ConditionalOnProperty(prefix = "chargeshare.auth", name = "development-otp-enabled", havingValue = "true")
@RestController
@RequestMapping("/api/v1/auth/otp")
public class DevelopmentOtpController {
	private final OtpService otpService;

	public DevelopmentOtpController(OtpService otpService) {
		this.otpService = otpService;
	}

	@PostMapping("/challenges")
	public OtpChallengeResponse start(@Valid @RequestBody StartOtpRequest request) {
		return otpService.start(request.phoneE164());
	}

	@PostMapping("/sessions")
	public ResponseEntity<SessionResponse> verify(@Valid @RequestBody VerifyOtpRequest request) {
		return otpService.verify(request.challengeId(), request.code())
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
	}
}
