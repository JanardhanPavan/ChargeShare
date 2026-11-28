package in.chargeshare.api.auth;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import in.chargeshare.api.auth.AuthDtos.OtpChallengeResponse;
import in.chargeshare.api.auth.AuthDtos.ProfileResponse;
import in.chargeshare.api.auth.AuthDtos.SessionResponse;
import in.chargeshare.api.config.JdbcTimes;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static in.chargeshare.api.auth.AuthDtos.StartOtpRequest;
import static in.chargeshare.api.auth.AuthDtos.VerifyOtpRequest;

/** Production OTP via Twilio Verify. Secrets are supplied only through environment configuration. */
@Profile("production")
@ConditionalOnProperty(prefix = "chargeshare.auth.sms", name = "provider", havingValue = "twilio")
@RestController
@RequestMapping("/api/v1/auth/otp")
public class TwilioOtpController {
	private static final Duration OTP_TTL = Duration.ofMinutes(5);
	private static final Duration SESSION_TTL = Duration.ofDays(30);
	private static final int MAX_ATTEMPTS = 5;

	private final JdbcTemplate jdbc;
	private final PasswordEncoder passwordEncoder;
	private final HttpClient httpClient;
	private final String accountSid;
	private final String authToken;
	private final String verifyServiceSid;
	private final SecureRandom random = new SecureRandom();

	public TwilioOtpController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
			@Value("${chargeshare.auth.twilio.account-sid}") String accountSid,
			@Value("${chargeshare.auth.twilio.auth-token}") String authToken,
			@Value("${chargeshare.auth.twilio.verify-service-sid}") String verifyServiceSid) {
		this.jdbc = jdbc;
		this.passwordEncoder = passwordEncoder;
		this.accountSid = accountSid;
		this.authToken = authToken;
		this.verifyServiceSid = verifyServiceSid;
		if (accountSid.isBlank() || authToken.isBlank() || verifyServiceSid.isBlank()) {
			throw new IllegalStateException("Twilio Verify is enabled but its account SID, auth token, or service SID is missing");
		}
		this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
	}

	@PostMapping("/challenges")
	@Transactional
	public OtpChallengeResponse start(@Valid @RequestBody StartOtpRequest request) {
		Instant now = Instant.now();
		jdbc.update("DELETE FROM sms_otp_challenges WHERE expires_at < ?",
				JdbcTimes.timestamp(now.minus(Duration.ofHours(24))));
		Integer recent = jdbc.queryForObject("SELECT count(*) FROM sms_otp_challenges WHERE phone_e164 = ? AND created_at > ?",
				Integer.class, request.phoneE164(), JdbcTimes.timestamp(now.minus(Duration.ofHours(1))));
		Boolean cooldown = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM sms_otp_challenges WHERE phone_e164 = ? AND created_at > ?)",
				Boolean.class, request.phoneE164(), JdbcTimes.timestamp(now.minusSeconds(60)));
		if ((recent != null && recent >= 5) || Boolean.TRUE.equals(cooldown)) {
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another code");
		}

		UUID challengeId = UUID.randomUUID();
		Instant expiresAt = now.plus(OTP_TTL);
		String codeHash = passwordEncoder.encode(UUID.randomUUID().toString());
		jdbc.update("INSERT INTO sms_otp_challenges (id, phone_e164, code_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
				challengeId, request.phoneE164(), codeHash, JdbcTimes.timestamp(now), JdbcTimes.timestamp(expiresAt));
		try {
			callTwilio("Verifications", form("To", request.phoneE164(), "Channel", "sms"));
		} catch (RuntimeException failure) {
			jdbc.update("UPDATE sms_otp_challenges SET consumed_at = now() WHERE id = ?", challengeId);
			throw failure;
		}
		return new OtpChallengeResponse(challengeId, expiresAt, null, "A one-time code was sent by SMS. It expires in five minutes.");
	}

	@PostMapping("/sessions")
	@Transactional
	public ResponseEntity<SessionResponse> verify(@Valid @RequestBody VerifyOtpRequest request) {
		var challenges = jdbc.query("SELECT phone_e164, expires_at, consumed_at, attempts FROM sms_otp_challenges WHERE id = ? FOR UPDATE",
				(rs, row) -> new Challenge(rs.getString("phone_e164"), rs.getTimestamp("expires_at").toInstant(),
					rs.getTimestamp("consumed_at") == null ? null : rs.getTimestamp("consumed_at").toInstant(), rs.getInt("attempts")),
				request.challengeId());
		if (challenges.isEmpty()) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		Challenge challenge = challenges.getFirst();
		if (challenge.consumedAt() != null || !challenge.expiresAt().isAfter(Instant.now()) || challenge.attempts() >= MAX_ATTEMPTS) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}

		jdbc.update("UPDATE sms_otp_challenges SET attempts = attempts + 1 WHERE id = ?", request.challengeId());
		try {
			String response = callTwilio("VerificationCheck", form("To", challenge.phoneE164(), "Code", request.code()));
			java.util.regex.Matcher status = java.util.regex.Pattern.compile("\\\"status\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").matcher(response);
			if (!status.find() || !"approved".equals(status.group(1))) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		} catch (TwilioFailure failure) {
			if (failure.statusCode() == 400 || failure.statusCode() == 404) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
			throw failure;
		}
		jdbc.update("UPDATE sms_otp_challenges SET consumed_at = now() WHERE id = ?", request.challengeId());

		UUID userId = findOrCreateVerifiedUser(challenge.phoneE164());
		UUID sessionId = UUID.randomUUID();
		String accessToken = SessionTokens.generate(random);
		Instant expiresAt = Instant.now().plus(SESSION_TTL);
		jdbc.update("INSERT INTO user_sessions (id, user_id, token_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
				sessionId, userId, SessionTokens.hash(accessToken), JdbcTimes.timestamp(Instant.now()), JdbcTimes.timestamp(expiresAt));
		List<String> roles = jdbc.query("SELECT role FROM user_roles WHERE user_id = ? ORDER BY role", (rs, row) -> rs.getString("role"), userId);
		ProfileResponse profile = jdbc.queryForObject("SELECT id, phone_e164, display_name, phone_verified_at FROM app_users WHERE id = ?",
				(rs, row) -> new ProfileResponse(rs.getObject("id", UUID.class), rs.getString("phone_e164"),
					rs.getString("display_name"), rs.getTimestamp("phone_verified_at").toInstant(), roles), userId);
		return ResponseEntity.ok(new SessionResponse(accessToken, "Bearer", expiresAt, profile));
	}

	private UUID findOrCreateVerifiedUser(String phone) {
		var existing = jdbc.query("SELECT id, deleted_at FROM app_users WHERE phone_e164 = ?",
				(rs, row) -> new ExistingUser(rs.getObject("id", UUID.class), rs.getTimestamp("deleted_at") != null), phone);
		if (!existing.isEmpty()) {
			if (existing.getFirst().deleted()) throw new ResponseStatusException(HttpStatus.GONE, "This account is no longer available");
			jdbc.update("UPDATE app_users SET phone_verified_at = COALESCE(phone_verified_at, now()), updated_at = now() WHERE id = ?", existing.getFirst().id());
			return existing.getFirst().id();
		}
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO app_users (id, phone_e164, phone_verified_at) VALUES (?, ?, now())", id, phone);
		jdbc.update("INSERT INTO user_roles (user_id, role) VALUES (?, 'DRIVER')", id);
		return id;
	}

	private String callTwilio(String resource, String body) {
		String credentials = Base64.getEncoder().encodeToString((accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));
		URI endpoint = URI.create("https://verify.twilio.com/v2/Services/" + verifyServiceSid + "/" + resource);
		HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10))
				.header("Authorization", "Basic " + credentials)
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(body)).build();
		try {
			HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new TwilioFailure(response.statusCode(), "The SMS service could not complete the request. Check provider configuration and try again.");
			}
			return response.body();
		} catch (java.io.IOException error) {
			throw new TwilioFailure(502, "The SMS service could not be reached. Try again shortly.");
		} catch (InterruptedException error) {
			Thread.currentThread().interrupt();
			throw new TwilioFailure(502, "The SMS request was interrupted. Try again shortly.");
		}
	}

	private static String form(String... values) {
		StringBuilder body = new StringBuilder();
		for (int i = 0; i < values.length; i += 2) {
			if (!body.isEmpty()) body.append('&');
			body.append(URLEncoder.encode(values[i], StandardCharsets.UTF_8)).append('=')
					.append(URLEncoder.encode(values[i + 1], StandardCharsets.UTF_8));
		}
		return body.toString();
	}

	private record Challenge(String phoneE164, Instant expiresAt, Instant consumedAt, int attempts) {}
	private record ExistingUser(UUID id, boolean deleted) {}

	private static final class TwilioFailure extends ResponseStatusException {
		private final int statusCode;
		TwilioFailure(int statusCode, String message) { super(HttpStatus.BAD_GATEWAY, message); this.statusCode = statusCode; }
		int statusCode() { return statusCode; }
	}
}
