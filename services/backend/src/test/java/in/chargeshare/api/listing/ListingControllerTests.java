package in.chargeshare.api.listing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.listing.ListingController;
import in.chargeshare.api.listing.ListingDtos.CreateListingRequest;
import in.chargeshare.api.listing.ListingDtos.AddAvailabilityRequest;
import in.chargeshare.api.listing.ListingReviewController;

class ListingControllerTests {
	private static final AtomicInteger DB_IDS = new AtomicInteger();
	private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000991");
	private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000992");
	private static final UUID ADMIN_ID = UUID.fromString("00000000-0000-0000-0000-000000000993");
	private final ChargeSharePrincipal owner = new ChargeSharePrincipal(OWNER_ID, SESSION_ID,
			"+919876500991", "Listing Owner", List.of("DRIVER"));
	private final ChargeSharePrincipal admin = new ChargeSharePrincipal(ADMIN_ID, UUID.randomUUID(),
			"+919876500993", "Listing Admin", List.of("ADMIN"));

	ListingController listings;
	ListingReviewController reviews;
	JdbcTemplate jdbc;
	TransactionTemplate transactions;

	@BeforeEach
	void createOwner() {
		var dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:listing_test_" + DB_IDS.incrementAndGet() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
		jdbc = new JdbcTemplate(dataSource);
		transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
		jdbc.execute("CREATE TABLE app_users (id UUID PRIMARY KEY, deleted_at TIMESTAMP WITH TIME ZONE)");
		jdbc.execute("CREATE TABLE charger_listings (id UUID PRIMARY KEY, owner_user_id UUID NOT NULL, charger_model_id UUID, manual_charger_description VARCHAR(300), title VARCHAR(120) NOT NULL, physical_charger_confirmed BOOLEAN NOT NULL, safety_requirements_acknowledged BOOLEAN NOT NULL, exact_latitude DOUBLE PRECISION NOT NULL, exact_longitude DOUBLE PRECISION NOT NULL, approximate_latitude DOUBLE PRECISION NOT NULL, approximate_longitude DOUBLE PRECISION NOT NULL, address_private TEXT NOT NULL, price_per_hour_paise BIGINT NOT NULL, verification_status VARCHAR(20) NOT NULL, listing_status VARCHAR(20) NOT NULL, created_at TIMESTAMP WITH TIME ZONE DEFAULT now(), updated_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.execute("CREATE TABLE charger_manufacturers (id UUID PRIMARY KEY, display_name VARCHAR(200))");
		jdbc.execute("CREATE TABLE charger_models (id UUID PRIMARY KEY, manufacturer_id UUID, display_name VARCHAR(200), hardware_revision VARCHAR(100))");
		jdbc.execute("CREATE TABLE user_roles (user_id UUID NOT NULL, role VARCHAR(20) NOT NULL, PRIMARY KEY (user_id, role))");
		jdbc.execute("CREATE TABLE listing_review_events (id UUID PRIMARY KEY, listing_id UUID NOT NULL, reviewer_user_id UUID NOT NULL, decision VARCHAR(20) NOT NULL, previous_verification_status VARCHAR(20) NOT NULL, resulting_verification_status VARCHAR(20) NOT NULL, review_note TEXT NOT NULL, created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.execute("CREATE TABLE charger_availability (id UUID PRIMARY KEY, listing_id UUID NOT NULL, start_at TIMESTAMP WITH TIME ZONE NOT NULL, end_at TIMESTAMP WITH TIME ZONE NOT NULL, minimum_duration_minutes SMALLINT NOT NULL, maximum_duration_minutes SMALLINT NOT NULL, duration_step_minutes SMALLINT NOT NULL, created_at TIMESTAMP WITH TIME ZONE DEFAULT now())");
		jdbc.execute("CREATE TABLE bookings (id UUID PRIMARY KEY, listing_id UUID NOT NULL, availability_id UUID NOT NULL, status VARCHAR(30), reservation_expires_at TIMESTAMP WITH TIME ZONE)");
		jdbc.update("INSERT INTO app_users (id) VALUES (?)", OWNER_ID);
		jdbc.update("INSERT INTO app_users (id) VALUES (?)", ADMIN_ID);
		jdbc.update("INSERT INTO user_roles (user_id, role) VALUES (?, 'DRIVER')", OWNER_ID);
		listings = new ListingController(jdbc);
		reviews = new ListingReviewController(jdbc);
	}

	@Test
	void submittedListingIsPrivatePendingReviewAndPaused() {
		var response = transactions.execute(status -> listings.create(owner, new CreateListingRequest("Home charger", null,
				"Unidentified wall unit", 17.385, 78.4867, "Private street address", 5000L, true, true)));

		assertEquals("PENDING_REVIEW", response.verificationStatus());
		assertEquals("PAUSED", response.listingStatus());
		assertEquals(17.39, response.approximateLatitude());
		assertEquals("Private street address", jdbc.queryForObject(
				"SELECT address_private FROM charger_listings WHERE id = ?", String.class, response.id()));
		assertEquals(17.385, jdbc.queryForObject(
				"SELECT exact_latitude FROM charger_listings WHERE id = ?", Double.class, response.id()));
		assertEquals("OWNER", jdbc.queryForObject("SELECT role FROM user_roles WHERE user_id = ? AND role = 'OWNER'",
				String.class, OWNER_ID));
		transactions.execute(status -> listings.create(owner, new CreateListingRequest("Second charger", null, "Another unit",
				17.4, 78.5, "Another private address", 5000L, true, true)));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_roles WHERE user_id = ? AND role = 'OWNER'",
				Integer.class, OWNER_ID));
	}

	@Test
	void listingCannotBeSubmittedWithoutPhysicalConfirmation() {
		assertThrows(ResponseStatusException.class, () -> listings.create(owner,
				new CreateListingRequest("Home charger", null, "Unidentified wall unit", 17.385, 78.4867,
						"Private street address", 5000L, false, true)));
	}

	@Test
	void ownerEditsListingAndItReturnsToReviewWithPrivateFieldsOwnerOnly() {
		var listing = transactions.execute(status -> listings.create(owner, new CreateListingRequest("Home charger", null,
				"Wall charger", 17.385, 78.4867, "Private address", 5000L, true, true)));
		transactions.execute(status -> reviews.review(admin, listing.id(),
				new ListingReviewController.ReviewDecisionRequest("APPROVE", "Reviewed")));
		var updated = transactions.execute(status -> listings.update(owner, listing.id(), new CreateListingRequest("Updated charger",
				null, "Updated model label", 17.39, 78.48, "Updated private address", 6000L, true, true)));
		assertEquals("PENDING_REVIEW", updated.verificationStatus());
		assertEquals("PAUSED", updated.listingStatus());
		assertEquals("Updated model label", jdbc.queryForObject("SELECT manual_charger_description FROM charger_listings WHERE id = ?", String.class, listing.id()));
		var ownerDetails = listings.mineDetails(owner, listing.id());
		assertEquals("Updated private address", ownerDetails.privateAddress());
		assertEquals(17.39, ownerDetails.latitude());
		assertThrows(ResponseStatusException.class, () -> listings.mineDetails(admin, listing.id()));
	}

	@Test
	void approvalIsAuditedAndStillLeavesListingPaused() {
		var listing = transactions.execute(status -> listings.create(owner, new CreateListingRequest("Home charger", null,
				"Unidentified wall unit", 17.385, 78.4867, "Private street address", 5000L, true, true)));
		assertEquals(1, reviews.queue(admin).size());
		var result = transactions.execute(status -> reviews.review(admin, listing.id(),
				new ListingReviewController.ReviewDecisionRequest("approve", "Physical listing reviewed")));
		assertEquals("VERIFIED", result.verificationStatus());
		assertEquals("PAUSED", result.listingStatus());
		assertEquals("VERIFIED", jdbc.queryForObject("SELECT verification_status FROM charger_listings WHERE id = ?",
				String.class, listing.id()));
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM listing_review_events WHERE listing_id = ? AND reviewer_user_id = ?",
				Integer.class, listing.id(), ADMIN_ID));
		assertThrows(ResponseStatusException.class, () -> reviews.queue(owner));
		assertThrows(ResponseStatusException.class, () -> reviews.review(owner, listing.id(),
				new ListingReviewController.ReviewDecisionRequest("REJECT", "Not authorized")));
	}

	@Test
	void rejectedListingCannotBeReviewedAgain() {
		var listing = transactions.execute(status -> listings.create(owner, new CreateListingRequest("Home charger", null,
				"Unidentified wall unit", 17.385, 78.4867, "Private street address", 5000L, true, true)));
		transactions.execute(status -> reviews.review(admin, listing.id(),
				new ListingReviewController.ReviewDecisionRequest("REJECT", "Evidence is insufficient")));
		assertEquals("REJECTED", jdbc.queryForObject("SELECT verification_status FROM charger_listings WHERE id = ?",
				String.class, listing.id()));
		assertThrows(ResponseStatusException.class, () -> reviews.review(admin, listing.id(),
				new ListingReviewController.ReviewDecisionRequest("APPROVE", "Second review")));
	}

	@Test
	void onlyVerifiedListingCanReceiveAvailabilityAndActivateAfterScheduling() {
		var listing = transactions.execute(status -> listings.create(owner, new CreateListingRequest("Home charger", null,
				"Unidentified wall unit", 17.385, 78.4867, "Private street address", 5000L, true, true)));
		var start = java.time.Instant.now().plusSeconds(86_400);
		var end = start.plusSeconds(14_400);
		var window = new AddAvailabilityRequest(start, end, 30, 240, 30);
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> listings.addAvailability(owner, listing.id(), window)));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> listings.activate(owner, listing.id())));

		transactions.execute(status -> reviews.review(admin, listing.id(),
				new ListingReviewController.ReviewDecisionRequest("APPROVE", "Verified in review")));
		var createdWindow = transactions.execute(status -> listings.addAvailability(owner, listing.id(), window));
		assertEquals(1, listings.availability(owner, listing.id()).size());
		jdbc.update("INSERT INTO bookings (id, listing_id, availability_id, status, reservation_expires_at) VALUES (?, ?, ?, 'CANCELLED', ?)",
				UUID.randomUUID(), listing.id(), createdWindow.id(), java.time.Instant.now());
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> {
			listings.removeAvailability(owner, listing.id(), createdWindow.id()); return null;
		}));
		jdbc.update("DELETE FROM bookings WHERE availability_id = ?", createdWindow.id());
		transactions.execute(status -> { listings.removeAvailability(owner, listing.id(), createdWindow.id()); return null; });
		assertEquals(0, listings.availability(owner, listing.id()).size());
		transactions.execute(status -> listings.addAvailability(owner, listing.id(), window));
		assertThrows(ResponseStatusException.class, () -> transactions.execute(status -> listings.addAvailability(owner, listing.id(),
				new AddAvailabilityRequest(start.plusSeconds(1800), end.plusSeconds(1800), 30, 240, 30))));
		var active = transactions.execute(status -> listings.activate(owner, listing.id()));
		assertEquals("ACTIVE", active.listingStatus());
		assertThrows(ResponseStatusException.class, () -> listings.availability(
				new ChargeSharePrincipal(ADMIN_ID, UUID.randomUUID(), "+919876500993", "Other User", List.of("DRIVER")), listing.id()));
	}
}
