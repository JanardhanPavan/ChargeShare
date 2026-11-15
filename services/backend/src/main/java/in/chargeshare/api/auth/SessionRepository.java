package in.chargeshare.api.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SessionRepository {
	private final JdbcTemplate jdbc;

	public SessionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	public Optional<ChargeSharePrincipal> authenticate(String token) {
		List<ChargeSharePrincipal> found = jdbc.query("""
				SELECT u.id AS user_id, s.id AS session_id, u.phone_e164, u.display_name
				FROM user_sessions s JOIN app_users u ON u.id = s.user_id
				WHERE s.token_hash = ? AND s.revoked_at IS NULL AND s.expires_at > now() AND u.deleted_at IS NULL
			""", (rs, row) -> new ChargeSharePrincipal(rs.getObject("user_id", UUID.class),
				rs.getObject("session_id", UUID.class), rs.getString("phone_e164"), rs.getString("display_name"), List.of()),
				SessionTokens.hash(token));
		if (found.isEmpty()) return Optional.empty();
		ChargeSharePrincipal user = found.getFirst();
		List<String> roles = jdbc.query("SELECT role FROM user_roles WHERE user_id = ? ORDER BY role",
				(rs, row) -> rs.getString("role"), user.userId());
		return Optional.of(new ChargeSharePrincipal(user.userId(), user.sessionId(), user.phoneE164(), user.displayName(), roles));
	}

	public void revoke(UUID sessionId, UUID userId) {
		jdbc.update("UPDATE user_sessions SET revoked_at = now() WHERE id = ? AND user_id = ? AND revoked_at IS NULL", sessionId, userId);
	}
}
