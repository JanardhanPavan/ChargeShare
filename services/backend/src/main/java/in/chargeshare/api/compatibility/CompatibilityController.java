package in.chargeshare.api.compatibility;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/compatibility")
public class CompatibilityController {
	private final CompatibilityService compatibility;

	public CompatibilityController(CompatibilityService compatibility) {
		this.compatibility = compatibility;
	}

	@GetMapping
	public CompatibilityResult assess(
			@RequestParam UUID vehicleModelYearId,
			@RequestParam UUID chargerModelId) {
		return compatibility.assess(vehicleModelYearId, chargerModelId);
	}
}
