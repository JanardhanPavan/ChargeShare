package in.chargeshare.api.catalogue;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static in.chargeshare.api.catalogue.CatalogueDtos.*;

@Validated
@RestController
@RequestMapping("/api/v1/catalogue")
public class CatalogueController {
	private final CatalogueRepository catalogue;

	public CatalogueController(CatalogueRepository catalogue) {
		this.catalogue = catalogue;
	}

	@GetMapping("/vehicle-manufacturers")
	public PageResponse<Manufacturer> vehicleManufacturers(
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.vehicleManufacturers(search, limit, offset);
	}

	@GetMapping("/vehicle-models")
	public PageResponse<VehicleModel> vehicleModels(
			@RequestParam(required = false) UUID manufacturerId,
			@RequestParam(required = false) @Pattern(regexp = "TWO_WHEELER|THREE_WHEELER|FOUR_WHEELER") String category,
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.vehicleModels(manufacturerId, category, search, limit, offset);
	}

	@GetMapping("/vehicle-variants")
	public PageResponse<VehicleVariant> vehicleVariants(
			@RequestParam UUID modelId,
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.vehicleVariants(modelId, search, limit, offset);
	}

	@GetMapping("/vehicle-model-years")
	public PageResponse<VehicleModelYear> vehicleModelYears(
			@RequestParam UUID variantId,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.vehicleModelYears(variantId, limit, offset);
	}

	@GetMapping("/vehicle-model-years/{id}/specifications")
	public PageResponse<Specification> vehicleSpecifications(
			@PathVariable UUID id,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.vehicleSpecifications(id, limit, offset);
	}

	@GetMapping("/charger-manufacturers")
	public PageResponse<Manufacturer> chargerManufacturers(
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.chargerManufacturers(search, limit, offset);
	}

	@GetMapping("/charger-models")
	public PageResponse<ChargerModel> chargerModels(
			@RequestParam(required = false) UUID manufacturerId,
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.chargerModels(manufacturerId, search, limit, offset);
	}

	@GetMapping("/charger-models/{id}/specifications")
	public PageResponse<Specification> chargerSpecifications(
			@PathVariable UUID id,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.chargerSpecifications(id, limit, offset);
	}

	@GetMapping("/connectors")
	public PageResponse<NamedCatalogueValue> connectors(
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.connectors(search, limit, offset);
	}

	@GetMapping("/charging-standards")
	public PageResponse<NamedCatalogueValue> chargingStandards(
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int offset) {
		return catalogue.chargingStandards(search, limit, offset);
	}
}
