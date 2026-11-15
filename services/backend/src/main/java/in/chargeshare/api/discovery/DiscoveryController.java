package in.chargeshare.api.discovery;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import in.chargeshare.api.compatibility.CompatibilityService;
import in.chargeshare.api.compatibility.CompatibilityResult;

@RestController
@RequestMapping("/api/v1/discovery/chargers")
public class DiscoveryController {
	private final DiscoveryRepository discovery;
	private final CompatibilityService compatibility;

	public DiscoveryController(DiscoveryRepository discovery, CompatibilityService compatibility) {
		this.discovery = discovery;
		this.compatibility = compatibility;
	}

	@GetMapping
	public SearchResponse search(@RequestParam double latitude, @RequestParam double longitude,
			@RequestParam double radiusKm, @RequestParam UUID vehicleModelYearId,
			@RequestParam Instant startAt, @RequestParam Instant endAt) {
		if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90 || !Double.isFinite(longitude) || longitude < -180 || longitude > 180 ||
				!Double.isFinite(radiusKm) || radiusKm < 1 || radiusKm > 100) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Coordinates or search radius are invalid");
		}
		if (!discovery.vehicleYearExists(vehicleModelYearId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle model year not found");
		}
		long durationMinutes = Duration.between(startAt, endAt).toMinutes();
		if (!startAt.isAfter(Instant.now()) || !endAt.isAfter(startAt) || durationMinutes < 15 || durationMinutes > 1440) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search time must be a future interval of 15 minutes to 24 hours");
		}
		var candidates = discovery.findNearby(latitude, longitude, radiusKm * 1000, startAt, endAt);
		List<ChargerMatch> matches = candidates.stream().map(candidate -> toMatch(vehicleModelYearId, candidate)).toList();
		return new SearchResponse(latitude, longitude, radiusKm, vehicleModelYearId, startAt, endAt, true,
			"Availability is owner-confirmed schedule data, not live charger status. Owner acceptance does not confirm a paid booking.", matches);
	}

	private ChargerMatch toMatch(UUID vehicleModelYearId, DiscoveryCandidate candidate) {
		CompatibilityResult decision = candidate.chargerModelId() == null
				? null : compatibility.assess(vehicleModelYearId, candidate.chargerModelId());
		String outcome = decision == null ? "UNKNOWN" : decision.outcome();
		boolean verified = decision != null && decision.bookable();
		String reason = decision == null ? "CHARGER_NOT_IDENTIFIED" : decision.reason();
		return new ChargerMatch(candidate.listingId(), candidate.title(), candidate.latitude(), candidate.longitude(),
			candidate.distanceMetres() / 1000.0, candidate.chargerModelId(), candidate.pricePerHourPaise(),
			candidate.availabilityStart(), candidate.availabilityEnd(), candidate.minimumDurationMinutes(),
			candidate.maximumDurationMinutes(), candidate.durationStepMinutes(), candidate.ownerConfirmedAt(), candidate.averageRating(), candidate.reviewCount(),
			outcome, verified, reason, verified);
	}

	public record SearchResponse(double latitude, double longitude, double radiusKm, UUID vehicleModelYearId, Instant startAt,
			Instant endAt, boolean bookingEnabled, String availabilityNote, List<ChargerMatch> items) {}
	public record ChargerMatch(UUID listingId, String title, double approximateLatitude, double approximateLongitude,
		double distanceKm, UUID chargerModelId, long pricePerHourPaise, Instant availabilityStart,
		Instant availabilityEnd, int minimumDurationMinutes, int maximumDurationMinutes, int durationStepMinutes,
		Instant ownerConfirmedAt, double averageRating, int reviewCount, String compatibilityOutcome, boolean compatibilityVerified,
		String compatibilityReason, boolean bookable) {}
}
