package in.chargeshare.api.compatibility;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompatibilityPolicyTest {
	private final CompatibilityPolicy policy = new CompatibilityPolicy();

	@Test
	void missingRuleIsUnknownAndNeverBookable() {
		CompatibilityDecision result = policy.decide(evidence("VERIFIED", "VERIFIED", null, null, true, true));
		assertEquals("UNKNOWN", result.outcome());
		assertFalse(result.bookable());
		assertEquals("NO_COMPATIBILITY_RULE", result.reason());
	}

	@Test
	void conflictingActiveRulesAreUnknownAndNeverBookable() {
		CompatibilityEvidence evidence = new CompatibilityEvidence("VERIFIED", "VERIFIED", "COMPATIBLE", true,
				"VERIFIED", true, true, "Test source", "https://example.test/catalogue", null, 2);
		CompatibilityDecision result = policy.decide(evidence);
		assertEquals("UNKNOWN", result.outcome());
		assertFalse(result.bookable());
		assertEquals("CONFLICTING_ACTIVE_RULES", result.reason());
	}

	@Test
	void unverifiedCompatibleRuleIsNeverBookable() {
		CompatibilityDecision result = policy.decide(evidence("VERIFIED", "VERIFIED", "COMPATIBLE", "UNVERIFIED", true, true));
		assertEquals("UNKNOWN", result.outcome());
		assertFalse(result.bookable());
	}

	@Test
	void verifiedIncompatibleRuleCannotBeBooked() {
		CompatibilityDecision result = policy.decide(evidence("VERIFIED", "VERIFIED", "INCOMPATIBLE", "VERIFIED", true, true));
		assertEquals("INCOMPATIBLE", result.outcome());
		assertFalse(result.bookable());
	}

	@Test
	void verifiedRuleDoesNotOverrideUnverifiedVehicleOrCharger() {
		CompatibilityDecision vehicle = policy.decide(evidence("UNVERIFIED", "VERIFIED", "COMPATIBLE", "VERIFIED", true, true));
		CompatibilityDecision charger = policy.decide(evidence("VERIFIED", "UNDER_REVIEW", "COMPATIBLE", "VERIFIED", true, true));
		assertEquals("VEHICLE_NOT_VERIFIED", vehicle.reason());
		assertEquals("CHARGER_NOT_VERIFIED", charger.reason());
		assertFalse(vehicle.bookable());
		assertFalse(charger.bookable());
	}

	@Test
	void missingVerifiedConnectorOrStandardPreventsBooking() {
		CompatibilityDecision connector = policy.decide(evidence("VERIFIED", "VERIFIED", "COMPATIBLE", "VERIFIED", false, true));
		CompatibilityDecision standard = policy.decide(evidence("VERIFIED", "VERIFIED", "COMPATIBLE", "VERIFIED", true, false));
		assertEquals("NO_VERIFIED_SHARED_CONNECTOR", connector.reason());
		assertEquals("NO_VERIFIED_SHARED_STANDARD", standard.reason());
		assertFalse(connector.bookable());
		assertFalse(standard.bookable());
	}

	@Test
	void completeVerifiedEvidenceCanBeBookable() {
		CompatibilityDecision result = policy.decide(evidence("VERIFIED", "VERIFIED", "COMPATIBLE", "VERIFIED", true, true));
		assertEquals("COMPATIBLE", result.outcome());
		assertTrue(result.bookable());
	}

	private static CompatibilityEvidence evidence(String vehicle, String charger, String outcome,
			String ruleStatus, boolean connector, boolean standard) {
		return new CompatibilityEvidence(vehicle, charger, outcome, false, ruleStatus, connector, standard,
				"Test source", "https://example.test/catalogue", null, 1);
	}
}
