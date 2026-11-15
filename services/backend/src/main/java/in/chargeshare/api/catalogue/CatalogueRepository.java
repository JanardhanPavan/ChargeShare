package in.chargeshare.api.catalogue;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import static in.chargeshare.api.catalogue.CatalogueDtos.*;

@Repository
public class CatalogueRepository {
	private final JdbcTemplate jdbc;

	public CatalogueRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public PageResponse<Manufacturer> vehicleManufacturers(String search, int limit, int offset) {
		String predicate = " WHERE active AND (CAST(? AS VARCHAR) IS NULL OR LOWER(display_name) LIKE ?)";
		Object[] filter = new Object[] { search, like(search) };
		return page("SELECT count(*) FROM vehicle_manufacturers" + predicate,
				"SELECT id, slug, display_name FROM vehicle_manufacturers" + predicate +
						" ORDER BY display_name, id LIMIT ? OFFSET ?",
					(rs, row) -> new Manufacturer(rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("display_name")),
				filter, limit, offset);
	}

	public PageResponse<VehicleModel> vehicleModels(UUID manufacturerId, String category, String search, int limit, int offset) {
		String predicate = " WHERE vm.active AND m.active" +
				" AND (CAST(? AS UUID) IS NULL OR vm.manufacturer_id = CAST(? AS UUID))" +
				" AND (CAST(? AS VARCHAR) IS NULL OR vm.category = ?)" +
				" AND (CAST(? AS VARCHAR) IS NULL OR LOWER(vm.display_name) LIKE ? OR LOWER(m.display_name) LIKE ?)";
		Object[] filter = new Object[] { manufacturerId, manufacturerId, category, category, search,
				like(search), like(search) };
		String from = " FROM vehicle_models vm JOIN vehicle_manufacturers m ON m.id = vm.manufacturer_id";
		return page("SELECT count(*)" + from + predicate,
				"SELECT vm.id, vm.manufacturer_id, m.display_name AS manufacturer_name, vm.slug, vm.display_name, vm.category" +
						from + predicate + " ORDER BY m.display_name, vm.display_name, vm.id LIMIT ? OFFSET ?",
				(rs, row) -> new VehicleModel(rs.getObject("id", UUID.class), rs.getObject("manufacturer_id", UUID.class),
					rs.getString("manufacturer_name"), rs.getString("slug"), rs.getString("display_name"), rs.getString("category")),
				filter, limit, offset);
	}

	public PageResponse<VehicleVariant> vehicleVariants(UUID modelId, String search, int limit, int offset) {
		String predicate = " WHERE model_id = CAST(? AS UUID) AND active" +
				" AND (CAST(? AS VARCHAR) IS NULL OR LOWER(display_name) LIKE ?)";
		Object[] filter = new Object[] { modelId, search, like(search) };
		return page("SELECT count(*) FROM vehicle_variants" + predicate,
				"SELECT id, model_id, slug, display_name FROM vehicle_variants" + predicate +
						" ORDER BY display_name, id LIMIT ? OFFSET ?",
				(rs, row) -> new VehicleVariant(rs.getObject("id", UUID.class), rs.getObject("model_id", UUID.class),
					rs.getString("slug"), rs.getString("display_name")), filter, limit, offset);
	}

	public PageResponse<VehicleModelYear> vehicleModelYears(UUID variantId, int limit, int offset) {
		String predicate = " WHERE variant_id = CAST(? AS UUID)";
		Object[] filter = new Object[] { variantId };
		return page("SELECT count(*) FROM vehicle_model_years" + predicate,
				"SELECT id, variant_id, model_year, catalogue_status FROM vehicle_model_years" + predicate +
						" ORDER BY model_year DESC, id LIMIT ? OFFSET ?",
				(rs, row) -> new VehicleModelYear(rs.getObject("id", UUID.class), rs.getObject("variant_id", UUID.class),
					rs.getInt("model_year"), rs.getString("catalogue_status")), filter, limit, offset);
	}

	public PageResponse<Manufacturer> chargerManufacturers(String search, int limit, int offset) {
		String predicate = " WHERE active AND (CAST(? AS VARCHAR) IS NULL OR LOWER(display_name) LIKE ?)";
		Object[] filter = new Object[] { search, like(search) };
		return page("SELECT count(*) FROM charger_manufacturers" + predicate,
				"SELECT id, slug, display_name FROM charger_manufacturers" + predicate +
						" ORDER BY display_name, id LIMIT ? OFFSET ?",
				(rs, row) -> new Manufacturer(rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("display_name")),
				filter, limit, offset);
	}

	public PageResponse<ChargerModel> chargerModels(UUID manufacturerId, String search, int limit, int offset) {
		String from = " FROM charger_models cm JOIN charger_manufacturers m ON m.id = cm.manufacturer_id";
		String predicate = " WHERE m.active AND cm.catalogue_status <> 'DEPRECATED'" +
				" AND (CAST(? AS UUID) IS NULL OR cm.manufacturer_id = CAST(? AS UUID))" +
				" AND (CAST(? AS VARCHAR) IS NULL OR LOWER(cm.display_name) LIKE ? OR LOWER(m.display_name) LIKE ?)";
		Object[] filter = new Object[] { manufacturerId, manufacturerId, search, like(search), like(search) };
		return page("SELECT count(*)" + from + predicate,
				"SELECT cm.id, cm.manufacturer_id, m.display_name AS manufacturer_name, cm.slug, cm.display_name," +
						" cm.hardware_revision, cm.catalogue_status" + from + predicate +
						" ORDER BY m.display_name, cm.display_name, cm.hardware_revision, cm.id LIMIT ? OFFSET ?",
				(rs, row) -> new ChargerModel(rs.getObject("id", UUID.class), rs.getObject("manufacturer_id", UUID.class),
					rs.getString("manufacturer_name"), rs.getString("slug"), rs.getString("display_name"),
					rs.getString("hardware_revision"), rs.getString("catalogue_status")), filter, limit, offset);
	}

	public PageResponse<NamedCatalogueValue> connectors(String search, int limit, int offset) {
		return namedValues("connector_types", search, limit, offset);
	}

	public PageResponse<NamedCatalogueValue> chargingStandards(String search, int limit, int offset) {
		return namedValues("charging_standards", search, limit, offset);
	}

	private PageResponse<NamedCatalogueValue> namedValues(String table, String search, int limit, int offset) {
		// Table name is selected only by the repository methods above, never by a request value.
		String predicate = " WHERE verification_status <> 'DEPRECATED'" +
				" AND (CAST(? AS VARCHAR) IS NULL OR LOWER(display_name) LIKE ?)";
		Object[] filter = new Object[] { search, like(search) };
		return page("SELECT count(*) FROM " + table + predicate,
				"SELECT id, slug, display_name, verification_status FROM " + table + predicate +
						" ORDER BY display_name, id LIMIT ? OFFSET ?",
				(rs, row) -> new NamedCatalogueValue(rs.getObject("id", UUID.class), rs.getString("slug"),
					rs.getString("display_name"), rs.getString("verification_status")), filter, limit, offset);
	}

	public PageResponse<Specification> vehicleSpecifications(UUID modelYearId, int limit, int offset) {
		return specifications("vehicle_specifications", "vehicle_model_year_id", modelYearId, limit, offset);
	}

	public PageResponse<Specification> chargerSpecifications(UUID chargerModelId, int limit, int offset) {
		return specifications("charger_specifications", "charger_model_id", chargerModelId, limit, offset);
	}

	private PageResponse<Specification> specifications(String table, String foreignKey, UUID id, int limit, int offset) {
		String from = " FROM " + table + " s LEFT JOIN catalogue_sources cs ON cs.id = s.source_id";
		String predicate = " WHERE s." + foreignKey + " = CAST(? AS UUID)";
		Object[] filter = new Object[] { id };
		return page("SELECT count(*)" + from + predicate,
				"SELECT s.specification_key, s.value_text, s.value_numeric, s.unit, s.verification_status," +
						" cs.source_name, cs.source_uri, s.reviewed_at, s.revision" + from + predicate +
						" ORDER BY s.specification_key, s.revision DESC LIMIT ? OFFSET ?",
				(rs, row) -> new Specification(rs.getString("specification_key"), rs.getString("value_text"),
					rs.getBigDecimal("value_numeric"), rs.getString("unit"), rs.getString("verification_status"),
					rs.getString("source_name"), rs.getString("source_uri"), instant(rs, "reviewed_at"), rs.getInt("revision")),
				filter, limit, offset);
	}

	private <T> PageResponse<T> page(String countSql, String dataSql, RowMapper<T> mapper,
			Object[] filterArgs, int limit, int offset) {
		Long total = jdbc.queryForObject(countSql, Long.class, filterArgs);
		Object[] dataArgs = new Object[filterArgs.length + 2];
		System.arraycopy(filterArgs, 0, dataArgs, 0, filterArgs.length);
		dataArgs[filterArgs.length] = limit;
		dataArgs[filterArgs.length + 1] = offset;
		List<T> items = jdbc.query(dataSql, mapper, dataArgs);
		return PageResponse.of(items, offset, limit, total == null ? 0 : total);
	}

	private static String like(String search) {
		return search == null ? null : "%" + search.trim().toLowerCase() + "%";
	}

	private static java.time.Instant instant(ResultSet rs, String column) throws SQLException {
		Timestamp timestamp = rs.getTimestamp(column);
		return timestamp == null ? null : timestamp.toInstant();
	}
}
