package in.chargeshare.api.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import in.chargeshare.api.auth.AuthDtos.RefreshSessionRequest;
import in.chargeshare.api.auth.AuthDtos.RefreshSessionResponse;

@RestController
@RequestMapping("/api/v1/auth")
public class RefreshSessionController {
	private final AuthSessionService sessions;

	public RefreshSessionController(AuthSessionService sessions) { this.sessions = sessions; }

	@PostMapping("/refresh")
	public ResponseEntity<RefreshSessionResponse> refresh(@Valid @RequestBody RefreshSessionRequest request) {
		return sessions.refresh(request.refreshToken())
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
	}
}
