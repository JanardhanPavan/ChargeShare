package in.chargeshare.api.compatibility;

import java.time.Instant;

public record CompatibilityEvidence(
		String vehicleCatalogueStatus,
		String chargerCatalogueStatus,
		String ruleOutcome,
		boolean conflictingActiveRules,
		String ruleVerificationStatus,
		boolean verifiedSharedConnector,
		boolean verifiedSharedStandard,
		String sourceName,
		String sourceUri,
		Instant reviewedAt,
		Integer revision) {
}
