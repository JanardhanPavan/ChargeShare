package in.chargeshare.api.catalogue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class CatalogueDtos {
	private CatalogueDtos() {}

	public record Manufacturer(UUID id, String slug, String displayName) {}
	public record VehicleModel(UUID id, UUID manufacturerId, String manufacturerName, String slug,
			String displayName, String category) {}
	public record VehicleVariant(UUID id, UUID modelId, String slug, String displayName) {}
	public record VehicleModelYear(UUID id, UUID variantId, int modelYear, String catalogueStatus) {}
	public record ChargerModel(UUID id, UUID manufacturerId, String manufacturerName, String slug,
			String displayName, String hardwareRevision, String catalogueStatus) {}
	public record NamedCatalogueValue(UUID id, String slug, String displayName, String verificationStatus) {}
	public record Specification(String key, String textValue, BigDecimal numericValue, String unit,
			String verificationStatus, String sourceName, String sourceUri, Instant reviewedAt, int revision) {}
}
