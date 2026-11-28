package in.chargeshare.api.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Repository;

@Repository
public class SessionRepository {
	private final JdbcTemplate jdbc;
	private final JwtDecoder jwtDecoder;

	public SessionRepository(JdbcTemplate jdbc, JwtDecoder jwtDecoder) {
		this.jdbc = jdbc;
		this.jwtDecoder = jwtDecoder;
	}

	public Optional<ChargeSharePrincipal> authenticate(String token) {
		final Jwt jwt;
		final UUID userId;
		final UUID sessionId;
		try {
			jwt = jwtDecoder.decode(token);
			userId = UUID.fromString(jwt.getSubject());
			sessionId = UUID.fromString(jwt.getClaimAsString("sid"));
		} catch (JwtException | IllegalArgumentException invalidToken) {
			return Optional.empty();
		}
		List<ChargeSharePrincipal> found = jdbc.query("""
				SELECT u.id AS user_id, s.id AS session_id, u.phone_e164, u.display_name
				FROM user_sessions s JOIN app_users u ON u.id = s.user_id
				WHERE s.id = ? AND s.user_id = ? AND s.token_hash = ?
				  AND s.revoked_at IS NULL AND s.expires_at > now() AND u.deleted_at IS NULL
			""", (rs, row) -> new ChargeSharePrincipal(rs.getObject("user_id", UUID.class),
				rs.getObject("session_id", UUID.class), rs.getString("phone_e164"), rs.getString("display_name"), List.of()),
				sessionId, userId, SessionTokens.hash(token));
		if (found.isEmpty()) return Optional.empty();
		ChargeSharePrincipal user = found.getFirst();
		List<String> roles = jdbc.query("SELECT role FROM user_roles WHERE user_id = ? ORDER BY role",
				(rs, row) -> rs.getString("role"), user.userId());
		return Optional.of(new ChargeSharePrincipal(user.userId(), user.sessionId(), user.phoneE164(), user.displayName(), roles));
	}

	public void revoke(UUID sessionId, UUID userId) {
		jdbc.update("UPDATE user_sessions SET revoked_at = now() WHERE id = ? AND user_id = ? AND revoked_at IS NULL", sessionId, userId);
		jdbc.update("UPDATE user_refresh_tokens SET revoked_at = COALESCE(revoked_at, now()) WHERE session_id = ?", sessionId);
	}

	public void revokeAll(UUID userId) {
		jdbc.update("UPDATE user_sessions SET revoked_at = COALESCE(revoked_at, now()) WHERE user_id = ?", userId);
		jdbc.update("UPDATE user_refresh_tokens SET revoked_at = COALESCE(revoked_at, now()) WHERE session_id IN (SELECT id FROM user_sessions WHERE user_id = ?)", userId);
	}
}
