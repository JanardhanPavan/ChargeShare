package in.chargeshare.api.discovery;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import in.chargeshare.api.catalogue.PageResponse;
import in.chargeshare.api.config.JdbcTimes;

@Repository
public class DiscoveryRepository {
	private static final String BASE_FROM = """
			FROM charger_listings l
			JOIN charger_availability a ON a.listing_id = l.id
			LEFT JOIN (SELECT listing_id, AVG(rating) AS average_rating, COUNT(*) AS review_count FROM booking_reviews GROUP BY listing_id) r ON r.listing_id = l.id
			WHERE l.verification_status = 'VERIFIED' AND l.listing_status = 'ACTIVE'
			  AND a.start_at <= ? AND a.end_at >= ?
			""";
	private static final String SELECT_FIELDS = """
			SELECT l.id, l.charger_model_id, l.title, l.approximate_latitude, l.approximate_longitude,
			       l.price_per_hour_paise, a.start_at, a.end_at, a.created_at AS owner_confirmed_at,
			       a.minimum_duration_minutes, a.maximum_duration_minutes, a.duration_step_minutes,
			       COALESCE(r.average_rating, 0) AS average_rating, COALESCE(r.review_count, 0) AS review_count
			""";
	private static final String DISTANCE = "ST_Distance(ST_SetSRID(ST_MakePoint(l.approximate_longitude, l.approximate_latitude), 4326)::geography, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography)";
	private final JdbcTemplate jdbc;

	public DiscoveryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

	public List<DiscoveryCandidate> findNearby(double latitude, double longitude, double radiusMetres,
			Instant startAt, Instant endAt) {
		return findNearby(latitude, longitude, radiusMetres, startAt, endAt, 1000, 0,
				"DISTANCE", null, null, null).items();
	}

	public PageResponse<DiscoveryCandidate> findNearby(double latitude, double longitude, double radiusMetres,
			Instant startAt, Instant endAt, int limit, int offset, String sort,
			Long minimumPricePaise, Long maximumPricePaise, UUID chargerModelId) {
		int requestedMinutes = Math.toIntExact(Duration.between(startAt, endAt).toMinutes());
		StringBuilder filters = new StringBuilder(BASE_FROM);
		List<Object> filterArgs = new ArrayList<>(List.of(JdbcTimes.timestamp(startAt), JdbcTimes.timestamp(endAt)));

		if (isPostgres()) {
			if (minimumPricePaise != null) { filters.append(" AND l.price_per_hour_paise >= ?"); filterArgs.add(minimumPricePaise); }
			if (maximumPricePaise != null) { filters.append(" AND l.price_per_hour_paise <= ?"); filterArgs.add(maximumPricePaise); }
			if (chargerModelId != null) { filters.append(" AND l.charger_model_id = ?"); filterArgs.add(chargerModelId); }
			filters.append(" AND a.minimum_duration_minutes <= ? AND a.maximum_duration_minutes >= ? AND MOD(? - a.minimum_duration_minutes, a.duration_step_minutes) = 0");
			filterArgs.add(requestedMinutes);
			filterArgs.add(requestedMinutes);
			filterArgs.add(requestedMinutes);
			String spatial = " AND ST_DWithin(ST_SetSRID(ST_MakePoint(l.approximate_longitude, l.approximate_latitude), 4326)::geography, " +
					"ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)";
			List<Object> countArgs = new ArrayList<>(filterArgs);
			countArgs.add(longitude); countArgs.add(latitude); countArgs.add(radiusMetres);
			Long total = jdbc.queryForObject("SELECT count(*) " + filters + spatial, Long.class, countArgs.toArray());
			List<Object> args = new ArrayList<>(); args.add(longitude); args.add(latitude); args.addAll(filterArgs);
			args.add(longitude); args.add(latitude); args.add(radiusMetres); args.add(limit); args.add(offset);
			String orderBy = postgresOrder(sort);
			List<DiscoveryCandidate> items = jdbc.query(SELECT_FIELDS + ", " + DISTANCE + " AS distance_metres " + filters + spatial +
					" ORDER BY " + orderBy + " LIMIT ? OFFSET ?", (rs, row) -> map(rs, rs.getLong("distance_metres")), args.toArray());
			return PageResponse.of(items, offset, limit, total == null ? 0 : total);
		}

		List<DiscoveryCandidate> candidates = jdbc.query(SELECT_FIELDS + ", 0 AS distance_metres " + filters + " ORDER BY a.start_at, l.id LIMIT 5000",
				(rs, row) -> map(rs, Math.round(haversineMetres(latitude, longitude, rs.getDouble("approximate_latitude"), rs.getDouble("approximate_longitude")))),
				filterArgs.toArray());
		List<DiscoveryCandidate> nearby = candidates.stream()
				.filter(candidate -> candidate.distanceMetres() <= radiusMetres)
				.filter(candidate -> supportsDuration(candidate, requestedMinutes))
				.filter(candidate -> minimumPricePaise == null || candidate.pricePerHourPaise() >= minimumPricePaise)
				.filter(candidate -> maximumPricePaise == null || candidate.pricePerHourPaise() <= maximumPricePaise)
				.filter(candidate -> chargerModelId == null || chargerModelId.equals(candidate.chargerModelId()))
				.toList();
		Comparator<DiscoveryCandidate> comparator = switch (sort) {
			case "PRICE" -> Comparator.comparingLong(DiscoveryCandidate::pricePerHourPaise);
			case "RATING" -> Comparator.comparingDouble(DiscoveryCandidate::averageRating).reversed();
			case "AVAILABILITY" -> Comparator.comparing(DiscoveryCandidate::availabilityStart);
			default -> Comparator.comparingLong(DiscoveryCandidate::distanceMetres);
		};
		List<DiscoveryCandidate> sorted = nearby.stream().sorted(comparator
				.thenComparingLong(DiscoveryCandidate::distanceMetres)
				.thenComparing(DiscoveryCandidate::availabilityStart)
				.thenComparing(DiscoveryCandidate::listingId)).toList();
		List<DiscoveryCandidate> page = sorted.stream().skip(offset).limit(limit).toList();
		return PageResponse.of(page, offset, limit, sorted.size());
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

	private static String postgresOrder(String sort) {
		return switch (sort) {
			case "PRICE" -> "l.price_per_hour_paise, distance_metres, a.start_at, l.id";
			case "RATING" -> "average_rating DESC, review_count DESC, distance_metres, a.start_at, l.id";
			case "AVAILABILITY" -> "a.start_at, distance_metres, l.id";
			default -> "distance_metres, a.start_at, l.id";
		};
	}

	private static DiscoveryCandidate map(java.sql.ResultSet rs, long distanceMetres) throws SQLException {
		return new DiscoveryCandidate(rs.getObject("id", UUID.class), rs.getObject("charger_model_id", UUID.class),
			rs.getString("title"), rs.getDouble("approximate_latitude"), rs.getDouble("approximate_longitude"),
			distanceMetres, rs.getLong("price_per_hour_paise"), rs.getTimestamp("start_at").toInstant(),
			rs.getTimestamp("end_at").toInstant(), rs.getInt("minimum_duration_minutes"),
			rs.getInt("maximum_duration_minutes"), rs.getInt("duration_step_minutes"),
			rs.getTimestamp("owner_confirmed_at").toInstant(), rs.getDouble("average_rating"), rs.getInt("review_count"));
	}

	private static double haversineMetres(double lat1, double lon1, double lat2, double lon2) {
		double earthRadiusMetres = 6_371_008.8;
		double dLat = Math.toRadians(lat2 - lat1);
		double dLon = Math.toRadians(lon2 - lon1);
		double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(lat1)) *
			Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
		return 2 * earthRadiusMetres * Math.asin(Math.sqrt(a));
	}

	private static boolean supportsDuration(DiscoveryCandidate candidate, int requestedMinutes) {
		return requestedMinutes > 0 && requestedMinutes >= candidate.minimumDurationMinutes()
				&& requestedMinutes <= candidate.maximumDurationMinutes()
				&& candidate.durationStepMinutes() > 0
				&& (requestedMinutes - candidate.minimumDurationMinutes()) % candidate.durationStepMinutes() == 0;
	}
}
