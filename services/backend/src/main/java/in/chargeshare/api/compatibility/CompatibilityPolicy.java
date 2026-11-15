package in.chargeshare.api.compatibility;

import org.springframework.stereotype.Component;

@Component
public class CompatibilityPolicy {
	public CompatibilityDecision decide(CompatibilityEvidence evidence) {
		if (evidence.conflictingActiveRules()) {
			return unknown("CONFLICTING_ACTIVE_RULES");
		}
		if (evidence.ruleOutcome() == null) {
			return unknown("NO_COMPATIBILITY_RULE");
		}
		if ("INCOMPATIBLE".equals(evidence.ruleOutcome()) && "VERIFIED".equals(evidence.ruleVerificationStatus())) {
			return new CompatibilityDecision("INCOMPATIBLE", false, "VERIFIED_INCOMPATIBLE_RULE");
		}
		if (!"VERIFIED".equals(evidence.ruleVerificationStatus())) {
			return unknown("RULE_NOT_VERIFIED");
		}
		if (!"COMPATIBLE".equals(evidence.ruleOutcome())) {
			return unknown("COMPATIBILITY_UNKNOWN");
		}
		if (!"VERIFIED".equals(evidence.vehicleCatalogueStatus())) {
			return unknown("VEHICLE_NOT_VERIFIED");
		}
		if (!"VERIFIED".equals(evidence.chargerCatalogueStatus())) {
			return unknown("CHARGER_NOT_VERIFIED");
		}
		if (!evidence.verifiedSharedConnector()) {
			return unknown("NO_VERIFIED_SHARED_CONNECTOR");
		}
		if (!evidence.verifiedSharedStandard()) {
			return unknown("NO_VERIFIED_SHARED_STANDARD");
		}
		return new CompatibilityDecision("COMPATIBLE", true, "VERIFIED_MATCH");
	}

	private static CompatibilityDecision unknown(String reason) {
		return new CompatibilityDecision("UNKNOWN", false, reason);
	}
}
