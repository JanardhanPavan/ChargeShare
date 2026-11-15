package in.chargeshare.api.discovery;

import java.sql.SQLException;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import in.chargeshare.api.config.JdbcTimes;

@Repository
public class DiscoveryRepository {
	private static final String BASE_SELECT = """
			SELECT l.id, l.charger_model_id, l.title, l.approximate_latitude, l.approximate_longitude,
			       l.price_per_hour_paise, a.start_at, a.end_at, a.created_at AS owner_confirmed_at, a.minimum_duration_minutes,
			       a.maximum_duration_minutes, a.duration_step_minutes,
			       COALESCE(r.average_rating, 0) AS average_rating, COALESCE(r.review_count, 0) AS review_count
			FROM charger_listings l
			JOIN charger_availability a ON a.listing_id = l.id
			LEFT JOIN (SELECT listing_id, AVG(rating) AS average_rating, COUNT(*) AS review_count FROM booking_reviews GROUP BY listing_id) r ON r.listing_id = l.id
			WHERE l.verification_status = 'VERIFIED' AND l.listing_status = 'ACTIVE'
			  AND a.start_at <= ? AND a.end_at >= ?
			""";
	private static final String POSTGIS_SELECT = """
			SELECT l.id, l.charger_model_id, l.title, l.approximate_latitude, l.approximate_longitude,
			       l.price_per_hour_paise, a.start_at, a.end_at, a.created_at AS owner_confirmed_at, a.minimum_duration_minutes,
			       a.maximum_duration_minutes, a.duration_step_minutes,
			       COALESCE(r.average_rating, 0) AS average_rating, COALESCE(r.review_count, 0) AS review_count,
			       ST_Distance(ST_SetSRID(ST_MakePoint(l.approximate_longitude, l.approximate_latitude), 4326)::geography,
			                   ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography) AS distance_metres
			FROM charger_listings l
			JOIN charger_availability a ON a.listing_id = l.id
			LEFT JOIN (SELECT listing_id, AVG(rating) AS average_rating, COUNT(*) AS review_count FROM booking_reviews GROUP BY listing_id) r ON r.listing_id = l.id
			WHERE l.verification_status = 'VERIFIED' AND l.listing_status = 'ACTIVE'
			  AND a.start_at <= ? AND a.end_at >= ?
			  AND ST_DWithin(
			    ST_SetSRID(ST_MakePoint(l.approximate_longitude, l.approximate_latitude), 4326)::geography,
			    ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)
			ORDER BY distance_metres, a.start_at
			LIMIT 1000
			""";
	private final JdbcTemplate jdbc;

	public DiscoveryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	public List<DiscoveryCandidate> findNearby(double latitude, double longitude, double radiusMetres,
			java.time.Instant startAt, java.time.Instant endAt) {
		long requestedMinutes = Duration.between(startAt, endAt).toMinutes();
		if (isPostgres()) {
			return jdbc.query(POSTGIS_SELECT, (rs, row) -> map(rs, rs.getLong("distance_metres")),
				longitude, latitude, JdbcTimes.timestamp(startAt), JdbcTimes.timestamp(endAt), longitude, latitude, radiusMetres).stream()
				.filter(candidate -> supportsDuration(candidate, requestedMinutes)).toList();
		}
	List<DiscoveryCandidate> nearby = jdbc.query(BASE_SELECT + " ORDER BY a.start_at LIMIT 5000",
			(rs, row) -> map(rs, Math.round(haversineMetres(latitude, longitude,
				rs.getDouble("approximate_latitude"), rs.getDouble("approximate_longitude")))),
				JdbcTimes.timestamp(startAt), JdbcTimes.timestamp(endAt));
	return nearby.stream().filter(candidate -> candidate.distanceMetres() <= radiusMetres)
			.filter(candidate -> supportsDuration(candidate, requestedMinutes))
			.sorted(Comparator.comparingLong(DiscoveryCandidate::distanceMetres).thenComparing(DiscoveryCandidate::availabilityStart))
			.limit(1000).toList();
	}

	public boolean vehicleYearExists(UUID vehicleModelYearId) {
		Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM vehicle_model_years WHERE id = ? AND catalogue_status <> 'DEPRECATED')",
				Boolean.class, vehicleModelYearId);
		return Boolean.TRUE.equals(exists);
	}

	private boolean isPostgres() {
		try (var connection = jdbc.getDataSource().getConnection()) {
			return connection.getMetaData().getDatabaseProductName().toLowerCase(java.util.Locale.ROOT).contains("postgresql");
		} catch (SQLException error) {
			throw new IllegalStateException("Unable to inspect the database type for discovery", error);
		}
	}

	private static DiscoveryCandidate map(java.sql.ResultSet rs, long distanceMetres) throws SQLException {
		return new DiscoveryCandidate(rs.getObject("id", UUID.class), rs.getObject("charger_model_id", UUID.class),
			rs.getString("title"), rs.getDouble("approximate_latitude"), rs.getDouble("approximate_longitude"),
			distanceMetres, rs.getLong("price_per_hour_paise"), rs.getTimestamp("start_at").toInstant(),
			rs.getTimestamp("end_at").toInstant(), rs.getInt("minimum_duration_minutes"),
			rs.getInt("maximum_duration_minutes"), rs.getInt("duration_step_minutes"),
			rs.getTimestamp("owner_confirmed_at").toInstant(), rs.getDouble("average_rating"), rs.getInt("review_count"));
	}

	private static boolean supportsDuration(DiscoveryCandidate candidate, long minutes) {
		return minutes >= candidate.minimumDurationMinutes() && minutes <= candidate.maximumDurationMinutes() &&
			(minutes - candidate.minimumDurationMinutes()) % candidate.durationStepMinutes() == 0;
	}

	private static double haversineMetres(double lat1, double lon1, double lat2, double lon2) {
		double earthRadiusMetres = 6_371_008.8;
		double dLat = Math.toRadians(lat2 - lat1);
		double dLon = Math.toRadians(lon2 - lon1);
		double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(lat1)) *
			Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
		return 2 * earthRadiusMetres * Math.asin(Math.sqrt(a));
	}
}
