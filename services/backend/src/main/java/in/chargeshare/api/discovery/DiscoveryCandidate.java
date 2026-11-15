package in.chargeshare.api.discovery;

import java.time.Instant;
import java.util.UUID;

public record DiscoveryCandidate(UUID listingId, UUID chargerModelId, String title,
		double latitude, double longitude, long distanceMetres, long pricePerHourPaise,
		Instant availabilityStart, Instant availabilityEnd, int minimumDurationMinutes,
		int maximumDurationMinutes, int durationStepMinutes, Instant ownerConfirmedAt,
		double averageRating, int reviewCount) {}
