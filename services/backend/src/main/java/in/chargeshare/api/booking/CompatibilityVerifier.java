package in.chargeshare.api.booking;

import java.util.UUID;

public interface CompatibilityVerifier {
	boolean isBookable(UUID vehicleModelYearId, UUID chargerModelId);
}
