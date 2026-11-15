package in.chargeshare.api.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import in.chargeshare.api.compatibility.CompatibilityPolicy;
import in.chargeshare.api.compatibility.CompatibilityRepository;
import in.chargeshare.api.compatibility.CompatibilityService;

class DiscoveryRepositoryTests {
	private final JdbcTemplate jdbc;
	private final DiscoveryRepository repository;
	private final UUID closeListing = UUID.fromString("00000000-0000-0000-0000-000000000701");
	private final UUID farListing = UUID.fromString("00000000-0000-0000-0000-000000000702");
	private final UUID unverifiedListing = UUID.fromString("00000000-0000-0000-0000-000000000703");
	private final UUID vehicleYear = UUID.fromString("00000000-0000-0000-0000-000000000704");

	DiscoveryRepositoryTests() {
		var source = new JdbcDataSource();
		source.setURL("jdbc:h2:mem:discovery_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
		jdbc = new JdbcTemplate(source);
		repository = new DiscoveryRepository(jdbc);
	}

	@BeforeEach
	void schema() {
		jdbc.execute("CREATE TABLE IF NOT EXISTS vehicle_model_years (id UUID PRIMARY KEY, catalogue_status VARCHAR(20) NOT NULL)");
		jdbc.execute("CREATE TABLE IF NOT EXISTS charger_listings (id UUID PRIMARY KEY, charger_model_id UUID, title VARCHAR(120), approximate_latitude DOUBLE PRECISION, approximate_longitude DOUBLE PRECISION, price_per_hour_paise BIGINT, verification_status VARCHAR(20), listing_status VARCHAR(20))");
		jdbc.execute("CREATE TABLE IF NOT EXISTS charger_availability (id UUID PRIMARY KEY, listing_id UUID, start_at TIMESTAMP WITH TIME ZONE, end_at TIMESTAMP WITH TIME ZONE, created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP, minimum_duration_minutes INTEGER, maximum_duration_minutes INTEGER, duration_step_minutes INTEGER)");
		jdbc.execute("CREATE TABLE IF NOT EXISTS booking_reviews (id UUID PRIMARY KEY, booking_id UUID, listing_id UUID, reviewer_user_id UUID, rating SMALLINT, comment VARCHAR(1000), created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.update("DELETE FROM booking_reviews");
		jdbc.update("DELETE FROM charger_availability");
		jdbc.update("DELETE FROM charger_listings");
		jdbc.update("DELETE FROM vehicle_model_years");
		jdbc.update("INSERT INTO vehicle_model_years (id, catalogue_status) VALUES (?, 'VERIFIED')", vehicleYear);
		insertListing(closeListing, 17.385, 78.4867, "VERIFIED", "ACTIVE", true);
		insertListing(farListing, 17.485, 78.4867, "VERIFIED", "ACTIVE", true);
		insertListing(unverifiedListing, 17.385, 78.4867, "PENDING_REVIEW", "PAUSED", true);
	}

	@Test
	void searchUsesRadiusVerifiedAndActiveFiltersAndRequestedAvailability() {
		Instant start = Instant.now().plusSeconds(86_400);
		Instant end = start.plusSeconds(3_600);
		var matches = repository.findNearby(17.385, 78.4867, 5_000, start, end);
		assertEquals(1, matches.size());
		assertEquals(closeListing, matches.getFirst().listingId());
		assertEquals(0, matches.getFirst().distanceMetres());
		assertTrue(!matches.getFirst().ownerConfirmedAt().isAfter(Instant.now()));
		assertTrue(matches.getFirst().ownerConfirmedAt().isAfter(Instant.now().minusSeconds(10)));
		assertTrue(Math.abs(java.time.Duration.between(start, matches.getFirst().availabilityStart()).toMillis()) < 100);
		var compatibility = new CompatibilityService(new CompatibilityRepository(jdbc), new CompatibilityPolicy());
		var response = new DiscoveryController(repository, compatibility).search(17.385, 78.4867, 5, vehicleYear, start, end);
		assertEquals("UNKNOWN", response.items().getFirst().compatibilityOutcome());
		assertEquals("CHARGER_NOT_IDENTIFIED", response.items().getFirst().compatibilityReason());
		assertTrue(!response.items().getFirst().compatibilityVerified());
		assertTrue(!response.items().getFirst().bookable());
		assertTrue(response.bookingEnabled());
		assertEquals(vehicleYear, response.vehicleModelYearId());
		assertTrue(response.availabilityNote().contains("does not confirm a paid booking"));
		jdbc.update("INSERT INTO booking_reviews (id, listing_id, rating) VALUES (?, ?, 5)", UUID.randomUUID(), closeListing);
		jdbc.update("INSERT INTO booking_reviews (id, listing_id, rating) VALUES (?, ?, 3)", UUID.randomUUID(), closeListing);
		var reviewed = repository.findNearby(17.385, 78.4867, 5_000, start, end).getFirst();
		assertEquals(4.0, reviewed.averageRating(), 0.01);
		assertEquals(2, reviewed.reviewCount());
	}

	@Test
	void rejectsUnknownVehicleYearBeforeSearching() {
		assertTrue(repository.vehicleYearExists(vehicleYear));
		assertTrue(!repository.vehicleYearExists(UUID.randomUUID()));
	}

	private void insertListing(UUID id, double latitude, double longitude, String verification, String status, boolean withAvailability) {
		jdbc.update("INSERT INTO charger_listings (id, title, approximate_latitude, approximate_longitude, price_per_hour_paise, verification_status, listing_status) VALUES (?, 'Home charger', ?, ?, 5000, ?, ?)",
				id, latitude, longitude, verification, status);
		if (withAvailability) {
			Instant start = Instant.now().plusSeconds(86_400);
			jdbc.update("INSERT INTO charger_availability (id, listing_id, start_at, end_at, minimum_duration_minutes, maximum_duration_minutes, duration_step_minutes) VALUES (?, ?, ?, ?, 30, 240, 30)",
				UUID.randomUUID(), id, start, start.plusSeconds(14_400));
		}
	}
}
