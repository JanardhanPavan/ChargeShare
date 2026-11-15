package in.chargeshare.api.auth;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.AuthDtos.OtpChallengeResponse;
import in.chargeshare.api.auth.AuthDtos.ProfileResponse;
import in.chargeshare.api.auth.AuthDtos.SessionResponse;
import in.chargeshare.api.config.JdbcTimes;

@Profile({"dev", "test"})
@ConditionalOnProperty(prefix = "chargeshare.auth", name = "development-otp-enabled", havingValue = "true")
@Service
public class OtpService {
	private static final Duration OTP_TTL = Duration.ofMinutes(5);
	private static final Duration SESSION_TTL = Duration.ofDays(30);
	private static final int MAX_ATTEMPTS = 5;
	private final JdbcTemplate jdbc;
	private final PasswordEncoder passwordEncoder;
	private final SecureRandom random = new SecureRandom();

	public OtpService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
		this.jdbc = jdbc;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public OtpChallengeResponse start(String phoneE164) {
		Instant now = Instant.now();
		jdbc.update("DELETE FROM otp_challenges WHERE expires_at < ?", JdbcTimes.timestamp(now.minus(Duration.ofHours(24))));
		Integer recent = jdbc.queryForObject("SELECT count(*) FROM otp_challenges WHERE phone_e164 = ? AND created_at > ?",
				Integer.class, phoneE164, JdbcTimes.timestamp(now.minus(Duration.ofHours(1))));
		Boolean cooldown = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM otp_challenges WHERE phone_e164 = ? AND created_at > ?)",
				Boolean.class, phoneE164, JdbcTimes.timestamp(now.minusSeconds(60)));
		if ((recent != null && recent >= 5) || Boolean.TRUE.equals(cooldown)) {
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another code");
		}

		String code = String.format("%06d", random.nextInt(1_000_000));
		UUID challengeId = UUID.randomUUID();
		Instant expiresAt = now.plus(OTP_TTL);
		jdbc.update("INSERT INTO otp_challenges (id, phone_e164, code_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
				challengeId, phoneE164, passwordEncoder.encode(code), JdbcTimes.timestamp(now), JdbcTimes.timestamp(expiresAt));
		return new OtpChallengeResponse(challengeId, expiresAt, code, "Development only. This code is not sent by SMS and does not verify real-world identity.");
	}

	@Transactional
	public Optional<SessionResponse> verify(UUID challengeId, String code) {
		var challenges = jdbc.query("SELECT id, phone_e164, code_hash, expires_at, consumed_at, attempts FROM otp_challenges WHERE id = ? FOR UPDATE",
				(rs, row) -> new Challenge(rs.getString("phone_e164"), rs.getString("code_hash"),
					rs.getTimestamp("expires_at").toInstant(), rs.getTimestamp("consumed_at") == null ? null : rs.getTimestamp("consumed_at").toInstant(),
					rs.getInt("attempts")), challengeId);
		if (challenges.isEmpty()) return Optional.empty();
		Challenge challenge = challenges.getFirst();
		if (challenge.consumedAt() != null || !challenge.expiresAt().isAfter(Instant.now()) || challenge.attempts() >= MAX_ATTEMPTS) {
			return Optional.empty();
		}
		boolean matches = passwordEncoder.matches(code, challenge.codeHash());
		jdbc.update("UPDATE otp_challenges SET attempts = attempts + 1, consumed_at = CASE WHEN ? THEN now() ELSE consumed_at END WHERE id = ?",
				matches, challengeId);
		if (!matches) return Optional.empty();

		UUID userId = findOrCreateUser(challenge.phoneE164());
		UUID sessionId = UUID.randomUUID();
		String accessToken = SessionTokens.generate(random);
		Instant expiresAt = Instant.now().plus(SESSION_TTL);
		jdbc.update("INSERT INTO user_sessions (id, user_id, token_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
				sessionId, userId, SessionTokens.hash(accessToken), JdbcTimes.timestamp(Instant.now()), JdbcTimes.timestamp(expiresAt));
		var roles = jdbc.query("SELECT role FROM user_roles WHERE user_id = ? ORDER BY role",
				(rs, row) -> rs.getString("role"), userId);
		ProfileResponse profile = jdbc.queryForObject("SELECT id, phone_e164, display_name, phone_verified_at FROM app_users WHERE id = ?",
			(rs, row) -> new ProfileResponse(rs.getObject("id", UUID.class), rs.getString("phone_e164"),
				rs.getString("display_name"), instant(rs.getTimestamp("phone_verified_at")), roles), userId);
		return Optional.of(new SessionResponse(accessToken, "Bearer", expiresAt, profile));
	}

	private UUID findOrCreateUser(String phoneE164) {
		var existing = jdbc.query("SELECT id, deleted_at FROM app_users WHERE phone_e164 = ?",
			(rs, row) -> new ExistingUser(rs.getObject("id", UUID.class), rs.getTimestamp("deleted_at") != null), phoneE164);
		if (!existing.isEmpty()) {
			if (existing.getFirst().deleted()) throw new ResponseStatusException(HttpStatus.GONE, "This account is no longer available");
			return existing.getFirst().id();
		}
		UUID id = UUID.randomUUID();
		// Development OTP proves only that the local flow worked; it must not assert phone ownership.
		jdbc.update("INSERT INTO app_users (id, phone_e164) VALUES (?, ?)", id, phoneE164);
		jdbc.update("INSERT INTO user_roles (user_id, role) VALUES (?, 'DRIVER')", id);
		return id;
	}

	private record Challenge(String phoneE164, String codeHash, Instant expiresAt, Instant consumedAt, int attempts) {}
	private record ExistingUser(UUID id, boolean deleted) {}
	private static Instant instant(java.sql.Timestamp value) { return value == null ? null : value.toInstant(); }
}
