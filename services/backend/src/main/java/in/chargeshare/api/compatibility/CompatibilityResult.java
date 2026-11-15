package in.chargeshare.api.compatibility;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CompatibilityResult(
		UUID vehicleModelYearId,
		UUID chargerModelId,
		String outcome,
		boolean bookable,
		String reason,
		String verificationStatus,
		String sourceName,
		String sourceUri,
		Instant reviewedAt,
		Integer ruleRevision,
		List<CompatibilitySource> evidenceSources) {
}
