package in.chargeshare.api.compatibility;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import in.chargeshare.api.booking.CompatibilityVerifier;

@Service
public class CompatibilityService implements CompatibilityVerifier {
	private final CompatibilityRepository repository;
	private final CompatibilityPolicy policy;

	public CompatibilityService(CompatibilityRepository repository, CompatibilityPolicy policy) {
		this.repository = repository;
		this.policy = policy;
	}

	public CompatibilityResult assess(UUID vehicleModelYearId, UUID chargerModelId) {
		CompatibilityEvidence evidence = repository.findEvidence(vehicleModelYearId, chargerModelId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle year or charger model not found"));
		CompatibilityDecision decision = policy.decide(evidence);
		return new CompatibilityResult(vehicleModelYearId, chargerModelId, decision.outcome(), decision.bookable(),
				decision.reason(), evidence.ruleVerificationStatus(), evidence.sourceName(), evidence.sourceUri(),
				evidence.reviewedAt(), evidence.revision(), repository.evidenceSources(vehicleModelYearId, chargerModelId));
	}

	@Override
	public boolean isBookable(UUID vehicleModelYearId, UUID chargerModelId) {
		return assess(vehicleModelYearId, chargerModelId).bookable();
	}
}
