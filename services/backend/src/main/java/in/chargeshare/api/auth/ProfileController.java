package in.chargeshare.api.auth;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import in.chargeshare.api.auth.AuthDtos.*;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/v1/me")
public class ProfileController {
	private final JdbcTemplate jdbc;
	private final SessionRepository sessions;

	public ProfileController(JdbcTemplate jdbc, SessionRepository sessions) {
		this.jdbc = jdbc;
		this.sessions = sessions;
	}

	@GetMapping
	public ProfileResponse profile(@AuthenticationPrincipal ChargeSharePrincipal user) {
		List<String> roles = roles(user.userId());
		var profile = jdbc.query("SELECT id, phone_e164, display_name, phone_verified_at FROM app_users WHERE id = ? AND deleted_at IS NULL",
				(rs, row) -> new ProfileResponse(rs.getObject("id", UUID.class), rs.getString("phone_e164"),
					rs.getString("display_name"), instant(rs.getTimestamp("phone_verified_at")), roles), user.userId());
		if (profile.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
		return profile.getFirst();
	}

	@PutMapping
	@Transactional
	public ProfileResponse updateProfile(@AuthenticationPrincipal ChargeSharePrincipal user,
			@Valid @RequestBody UpdateProfileRequest request) {
		requireActiveAccount(user.userId());
		jdbc.update("UPDATE app_users SET display_name = ?, updated_at = now() WHERE id = ? AND deleted_at IS NULL",
				request.displayName().trim(), user.userId());
		return profile(user);
	}

	@GetMapping("/vehicles")
	public List<VehicleResponse> vehicles(@AuthenticationPrincipal ChargeSharePrincipal user) {
		return jdbc.query("""
				SELECT uv.id, uv.vehicle_model_year_id, y.model_year, y.catalogue_status,
				       COALESCE(m.display_name, uv.manual_manufacturer) AS manufacturer,
				       COALESCE(mo.display_name, uv.manual_model) AS model, v.display_name AS variant,
				       uv.label, uv.created_at, mo.category AS catalogue_category, uv.manual_category,
				       uv.manual_charger_connector_type, uv.manual_max_ac_kw, uv.manual_max_dc_kw, uv.manual_charging_notes
				FROM user_vehicles uv
				LEFT JOIN vehicle_model_years y ON y.id = uv.vehicle_model_year_id
				LEFT JOIN vehicle_variants v ON v.id = y.variant_id
				LEFT JOIN vehicle_models mo ON mo.id = v.model_id
				LEFT JOIN vehicle_manufacturers m ON m.id = mo.manufacturer_id
				WHERE uv.user_id = ?
				ORDER BY uv.created_at DESC, uv.id
				""", (rs, row) -> new VehicleResponse(rs.getObject("id", UUID.class),
				rs.getObject("vehicle_model_year_id", UUID.class), (Integer) rs.getObject("model_year"),
				rs.getString("catalogue_status") == null ? "UNVERIFIED" : rs.getString("catalogue_status"),
				rs.getString("manufacturer"), rs.getString("model"), rs.getString("variant"), rs.getString("label"),
				rs.getTimestamp("created_at").toInstant(),
				rs.getString("catalogue_category") == null ? rs.getString("manual_category") : rs.getString("catalogue_category"),
				rs.getString("manual_charger_connector_type"), rs.getBigDecimal("manual_max_ac_kw"),
				rs.getBigDecimal("manual_max_dc_kw"), rs.getString("manual_charging_notes")), user.userId());
	}

	@PostMapping("/vehicles")
	@org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CREATED)
	@Transactional
	public VehicleResponse addVehicle(@AuthenticationPrincipal ChargeSharePrincipal user,
			@Valid @RequestBody AddVehicleRequest request) {
		requireActiveAccount(user.userId());
		var catalogue = jdbc.query("""
				SELECT y.id FROM vehicle_model_years y
				JOIN vehicle_variants v ON v.id = y.variant_id AND v.active
				JOIN vehicle_models m ON m.id = v.model_id AND m.active
				WHERE y.id = ? AND y.catalogue_status <> 'DEPRECATED'
				""", (rs, row) -> rs.getObject("id", UUID.class), request.vehicleModelYearId());
		if (catalogue.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle year not found");
		UUID id = UUID.randomUUID();
		try {
			jdbc.update("INSERT INTO user_vehicles (id, user_id, vehicle_model_year_id, label) VALUES (?, ?, ?, ?)",
					id, user.userId(), request.vehicleModelYearId(), normalizeLabel(request.label()));
		} catch (org.springframework.dao.DuplicateKeyException duplicate) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This vehicle is already in your garage");
		}
		return vehicles(user).stream().filter(vehicle -> vehicle.id().equals(id)).findFirst().orElseThrow();
	}

	@PostMapping("/vehicles/manual")
	@org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CREATED)
	@Transactional
	public VehicleResponse addManualVehicle(@AuthenticationPrincipal ChargeSharePrincipal user,
			@Valid @RequestBody AddManualVehicleRequest request) {
		requireActiveAccount(user.userId());
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO user_vehicles (id, user_id, manual_manufacturer, manual_model, manual_category,
					manual_charger_connector_type, manual_max_ac_kw, manual_max_dc_kw, manual_charging_notes, label)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""", id, user.userId(), request.manufacturer().trim(), request.model().trim(), request.vehicleCategory(),
				request.chargerConnectorType().trim(), request.maximumAcChargingKw(), request.maximumDcChargingKw(),
				request.chargingNotes() == null || request.chargingNotes().isBlank() ? null : request.chargingNotes().trim(),
				 normalizeLabel(request.label()));
		return vehicles(user).stream().filter(vehicle -> vehicle.id().equals(id)).findFirst().orElseThrow();
	}

	@DeleteMapping("/vehicles/{id}")
	@org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
	public void removeVehicle(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID id) {
		int deleted = jdbc.update("DELETE FROM user_vehicles WHERE id = ? AND user_id = ?", id, user.userId());
		if (deleted == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found");
	}

	@PostMapping("/sessions/revoke-current")
	@org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(@AuthenticationPrincipal ChargeSharePrincipal user) {
		sessions.revoke(user.sessionId(), user.userId());
	}

	@PostMapping("/sessions/revoke-all")
	@org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
	public void logoutAll(@AuthenticationPrincipal ChargeSharePrincipal user) {
		sessions.revokeAll(user.userId());
	}

	private static String normalizeLabel(String label) {
		return label == null || label.isBlank() ? null : label.trim();
	}

	private void requireActiveAccount(UUID userId) {
		var active = jdbc.query("SELECT id FROM app_users WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
				(rs, row) -> rs.getObject("id", UUID.class), userId);
		if (active.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
	}

	private List<String> roles(UUID userId) {
		return jdbc.query("SELECT role FROM user_roles WHERE user_id = ? ORDER BY role",
				(rs, row) -> rs.getString("role"), userId);
	}

	private static java.time.Instant instant(java.sql.Timestamp value) {
		return value == null ? null : value.toInstant();
	}
}
