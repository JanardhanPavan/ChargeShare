package in.chargeshare.api.config;

import java.sql.Timestamp;
import java.time.Instant;

public final class JdbcTimes {
	private JdbcTimes() {}

	public static Timestamp timestamp(Instant value) {
		return value == null ? null : Timestamp.from(value);
	}
}
