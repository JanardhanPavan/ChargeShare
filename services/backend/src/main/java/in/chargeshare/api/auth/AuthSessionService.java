package in.chargeshare.api.auth;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.chargeshare.api.auth.AuthDtos.ProfileResponse;
import in.chargeshare.api.auth.AuthDtos.RefreshSessionResponse;
import in.chargeshare.api.auth.AuthDtos.SessionResponse;
import in.chargeshare.api.config.JdbcTimes;

@Service
public class AuthSessionService {
	private static final Duration ACCESS_TTL = Duration.ofMinutes(15);
	private static final Duration REFRESH_TTL = Duration.ofDays(30);

	private final JdbcTemplate jdbc;
	private final JwtEncoder jwtEncoder;
	private final SecureRandom random = new SecureRandom();

	public AuthSessionService(JdbcTemplate jdbc, JwtEncoder jwtEncoder) {
		this.jdbc = jdbc;
		this.jwtEncoder = jwtEncoder;
	}

	@Transactional
	public SessionResponse createSession(UUID userId) {
		Instant now = Instant.now();
		UUID sessionId = UUID.randomUUID();
		Instant refreshExpiresAt = now.plus(REFRESH_TTL);
		String accessToken = issueAccessToken(userId, sessionId, now);
		String refreshToken = SessionTokens.generate(random);
		jdbc.update("INSERT INTO user_sessions (id, user_id, token_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
				sessionId, userId, SessionTokens.hash(accessToken), JdbcTimes.timestamp(now), JdbcTimes.timestamp(refreshExpiresAt));
		insertRefreshToken(sessionId, refreshToken, now, refreshExpiresAt);

		List<String> roles = roles(userId);
		ProfileResponse profile = jdbc.queryForObject(
				"SELECT id, phone_e164, display_name, phone_verified_at FROM app_users WHERE id = ? AND deleted_at IS NULL",
				(rs, row) -> new ProfileResponse(rs.getObject("id", UUID.class), rs.getString("phone_e164"),
					rs.getString("display_name"), rs.getTimestamp("phone_verified_at") == null ? null : rs.getTimestamp("phone_verified_at").toInstant(), roles), userId);
		return new SessionResponse(accessToken, "Bearer", now.plus(ACCESS_TTL), refreshToken, refreshExpiresAt, profile);
	}

	@Transactional
	public Optional<RefreshSessionResponse> refresh(String presentedToken) {
		String tokenHash = SessionTokens.hash(presentedToken);
		List<RefreshRow> rows = jdbc.query("""
				SELECT t.id AS token_id, t.session_id, t.expires_at AS token_expires_at, t.used_at, t.revoked_at AS token_revoked_at,
				       s.user_id, s.expires_at AS session_expires_at, s.revoked_at AS session_revoked_at
				FROM user_refresh_tokens t
				JOIN user_sessions s ON s.id = t.session_id
				JOIN app_users u ON u.id = s.user_id AND u.deleted_at IS NULL
				WHERE t.token_hash = ?
				FOR UPDATE
				""", (rs, row) -> new RefreshRow(rs.getObject("token_id", UUID.class), rs.getObject("session_id", UUID.class),
				rs.getTimestamp("token_expires_at").toInstant(), instant(rs.getTimestamp("used_at")), instant(rs.getTimestamp("token_revoked_at")),
				rs.getObject("user_id", UUID.class), rs.getTimestamp("session_expires_at").toInstant(), instant(rs.getTimestamp("session_revoked_at"))), tokenHash);
		if (rows.isEmpty()) return Optional.empty();
		RefreshRow row = rows.getFirst();
		Instant now = Instant.now();
		if (row.usedAt() != null) {
			// A consumed refresh token reused by its holder or a thief invalidates the session family.
			jdbc.update("UPDATE user_sessions SET revoked_at = COALESCE(revoked_at, ?) WHERE id = ?", JdbcTimes.timestamp(now), row.sessionId());
			jdbc.update("UPDATE user_refresh_tokens SET revoked_at = COALESCE(revoked_at, ?) WHERE session_id = ?", JdbcTimes.timestamp(now), row.sessionId());
			return Optional.empty();
		}
		if (row.tokenRevokedAt() != null || row.sessionRevokedAt() != null ||
				!row.tokenExpiresAt().isAfter(now) || !row.sessionExpiresAt().isAfter(now)) return Optional.empty();

		Instant accessExpiresAt = now.plus(ACCESS_TTL);
		String accessToken = issueAccessToken(row.userId(), row.sessionId(), now);
		String nextRefreshToken = SessionTokens.generate(random);
		UUID nextTokenId = UUID.randomUUID();
		jdbc.update("UPDATE user_refresh_tokens SET used_at = ?, replaced_by_id = ? WHERE id = ? AND used_at IS NULL AND revoked_at IS NULL",
				JdbcTimes.timestamp(now), nextTokenId, row.tokenId());
		jdbc.update("INSERT INTO user_refresh_tokens (id, session_id, token_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
				nextTokenId, row.sessionId(), SessionTokens.hash(nextRefreshToken), JdbcTimes.timestamp(now), JdbcTimes.timestamp(row.sessionExpiresAt()));
		jdbc.update("UPDATE user_sessions SET token_hash = ? WHERE id = ? AND revoked_at IS NULL",
				SessionTokens.hash(accessToken), row.sessionId());
		return Optional.of(new RefreshSessionResponse(accessToken, "Bearer", accessExpiresAt,
			nextRefreshToken, row.sessionExpiresAt()));
	}

	private String issueAccessToken(UUID userId, UUID sessionId, Instant issuedAt) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(JwtConfiguration.ISSUER)
				.subject(userId.toString())
				.id(UUID.randomUUID().toString())
				.issuedAt(issuedAt)
				.expiresAt(issuedAt.plus(ACCESS_TTL))
				.claim("sid", sessionId.toString())
				.build();
		return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
	}

	private void insertRefreshToken(UUID sessionId, String token, Instant createdAt, Instant expiresAt) {
		jdbc.update("INSERT INTO user_refresh_tokens (id, session_id, token_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
				UUID.randomUUID(), sessionId, SessionTokens.hash(token), JdbcTimes.timestamp(createdAt), JdbcTimes.timestamp(expiresAt));
	}

	private List<String> roles(UUID userId) {
		return jdbc.query("SELECT role FROM user_roles WHERE user_id = ? ORDER BY role", (rs, row) -> rs.getString("role"), userId);
	}

	private static Instant instant(java.sql.Timestamp timestamp) { return timestamp == null ? null : timestamp.toInstant(); }
	private record RefreshRow(UUID tokenId, UUID sessionId, Instant tokenExpiresAt, Instant usedAt, Instant tokenRevokedAt,
			UUID userId, Instant sessionExpiresAt, Instant sessionRevokedAt) {}
}
