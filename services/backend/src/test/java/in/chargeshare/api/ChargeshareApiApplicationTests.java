package in.chargeshare.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import com.jayway.jsonpath.JsonPath;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChargeshareApiApplicationTests {
	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void healthEndpointIsPublicAndVersioned() throws Exception {
		mockMvc.perform(get("/api/v1/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.application").value("ChargeShare"));
		mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
		mockMvc.perform(get("/readyz")).andExpect(status().isOk());
	}

	@Test
	void openApiIsAvailableInTestProfileAndDocumentsBearerAuthentication() throws Exception {
		MvcResult result = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.info.title").value("ChargeShare API"))
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
				.andExpect(jsonPath("$.paths['/api/v1/me'].get").exists())
				.andReturn();
		String contract = result.getResponse().getContentAsString();
		String[][] mobileClientOperations = {
				{"/api/v1/auth/otp/challenges", "post"}, {"/api/v1/auth/otp/sessions", "post"},
				{"/api/v1/auth/refresh", "post"}, {"/api/v1/me", "get"}, {"/api/v1/me", "put"},
				{"/api/v1/me/vehicles", "get"}, {"/api/v1/me/vehicles", "post"},
				{"/api/v1/catalogue/vehicle-manufacturers", "get"},
				{"/api/v1/catalogue/charger-manufacturers", "get"},
				{"/api/v1/catalogue/charger-models", "get"}, {"/api/v1/compatibility", "get"},
				{"/api/v1/discovery/chargers", "get"}, {"/api/v1/listings/{listingId}", "get"},
				{"/api/v1/me/listings", "get"}, {"/api/v1/me/listings", "post"},
				{"/api/v1/me/listings/{id}/availability", "get"}, {"/api/v1/me/listings/{id}/availability", "post"},
				{"/api/v1/me/bookings", "get"}, {"/api/v1/me/bookings", "post"},
				{"/api/v1/me/owner-bookings", "get"}, {"/api/v1/me/owner-bookings/{id}/decision", "put"},
				{"/api/v1/me/bookings/{id}/session-confirmations", "post"},
				{"/api/v1/me/bookings/{id}/review", "post"},
				{"/api/v1/me/bookings/{bookingId}/payments", "post"},
				{"/api/v1/me/payments/{paymentId}", "get"},
				{"/api/v1/me/payments/{paymentId}/simulate-success", "post"}
		};
		for (String[] operation : mobileClientOperations) {
			String expression = "$.paths['" + operation[0] + "']." + operation[1];
			assertTrue(JsonPath.read(contract, expression) != null,
					"OpenAPI contract is missing " + operation[1].toUpperCase() + " " + operation[0]);
		}
	}

	@Test
	void localExpoWebOriginCanCallApi() throws Exception {
		mockMvc.perform(options("/api/v1/auth/otp/challenges")
				.header("Origin", "http://localhost:8081")
				.header("Access-Control-Request-Method", "POST")
				.header("Access-Control-Request-Headers", "authorization,content-type,idempotency-key,x-payment-signature"))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
					.string("Access-Control-Allow-Origin", "http://localhost:8081"));
		mockMvc.perform(options("/api/v1/auth/otp/challenges")
				.header("Origin", "https://untrusted.example")
				.header("Access-Control-Request-Method", "POST"))
				.andExpect(status().isForbidden());
	}

	@Test
	void invalidRequestAndUnauthorizedResponsesUseConsistentProblemShape() throws Exception {
		mockMvc.perform(post("/api/v1/auth/otp/challenges").contentType(MediaType.APPLICATION_JSON)
				.content("{\"phoneE164\":\"not-a-phone\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.error").value("Bad Request"))
				.andExpect(jsonPath("$.path").value("/api/v1/auth/otp/challenges"))
				.andExpect(jsonPath("$.requestId").isNotEmpty())
				.andExpect(jsonPath("$.validationErrors.phoneE164").exists());
		mockMvc.perform(get("/api/v1/catalogue/connectors").param("limit", "101"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.requestId").isNotEmpty());
		mockMvc.perform(get("/api/v1/discovery/chargers"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.path").value("/api/v1/discovery/chargers"));
		mockMvc.perform(get("/api/v1/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.detail").value("Authentication is required or the session is invalid"))
				.andExpect(jsonPath("$.requestId").isNotEmpty());
	}

	@Test
	void expiredServerSessionCannotAccessPrivateApi() throws Exception {
		String phone = "+919876500019";
		MvcResult challenge = mockMvc.perform(post("/api/v1/auth/otp/challenges").contentType(MediaType.APPLICATION_JSON)
				.content("{\"phoneE164\":\"" + phone + "\"}"))
				.andExpect(status().isOk()).andReturn();
		String challengeBody = challenge.getResponse().getContentAsString();
		MvcResult session = mockMvc.perform(post("/api/v1/auth/otp/sessions").contentType(MediaType.APPLICATION_JSON)
				.content("{\"challengeId\":\"" + jsonString(challengeBody, "challengeId") + "\",\"code\":\"" +
					jsonString(challengeBody, "developmentCode") + "\"}"))
				.andExpect(status().isOk()).andReturn();
		String accessToken = jsonString(session.getResponse().getContentAsString(), "accessToken");
		jdbc.update("UPDATE user_sessions SET expires_at = ? WHERE user_id = (SELECT id FROM app_users WHERE phone_e164 = ?)",
				java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(1)), phone);
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + accessToken))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void publicCatalogueSearchReturnsPaginatedResults() throws Exception {
		mockMvc.perform(get("/api/v1/catalogue/vehicle-manufacturers").param("search", "test"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(1))
				.andExpect(jsonPath("$.items[0].slug").value("test-motor-works"))
				.andExpect(jsonPath("$.hasMore").value(false));
	}

	@Test
	void compatibilityWithoutRuleReturnsUnknownAndNotBookable() throws Exception {
		mockMvc.perform(get("/api/v1/compatibility")
				.param("vehicleModelYearId", "00000000-0000-0000-0000-000000000101")
				.param("chargerModelId", "00000000-0000-0000-0000-000000000201"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.outcome").value("UNKNOWN"))
				.andExpect(jsonPath("$.bookable").value(false))
				.andExpect(jsonPath("$.reason").value("NO_COMPATIBILITY_RULE"));
	}

	@Test
	void verifiedMockProviderCallbackCanBePostedWithoutAUserSession() throws Exception {
		mockMvc.perform(post("/api/v1/payments/webhooks/mock")
				.contentType(MediaType.APPLICATION_JSON)
				.header("X-Payment-Signature", "0".repeat(64))
				.content("""
						{"eventId":"evt-unauthorized","paymentAttemptId":"00000000-0000-0000-0000-000000000901",
						 "providerPaymentReference":"mock_test","amountPaise":5000,"currency":"INR","outcome":"CAPTURED"}
						"""))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void developmentOtpCreatesSessionProfileAndPrivateGarage() throws Exception {
		mockMvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer not-a-jwt"))
				.andExpect(status().isUnauthorized());
		String phone = "+919876500001";
		MvcResult challengeResult = mockMvc.perform(post("/api/v1/auth/otp/challenges")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"phoneE164\":\"" + phone + "\"}"))
				.andExpect(status().isOk()).andReturn();
		String challengeJson = challengeResult.getResponse().getContentAsString();
		String challengeId = jsonString(challengeJson, "challengeId");
		String code = jsonString(challengeJson, "developmentCode");
		String wrongCode = "000000".equals(code) ? "000001" : "000000";

		mockMvc.perform(post("/api/v1/auth/otp/sessions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"challengeId\":\"" + challengeId + "\",\"code\":\"" + wrongCode + "\"}"))
				.andExpect(status().isUnauthorized());
		MvcResult sessionResult = mockMvc.perform(post("/api/v1/auth/otp/sessions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"challengeId\":\"" + challengeId + "\",\"code\":\"" + code + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.profile.phoneE164").value(phone)).andReturn();
		String token = jsonString(sessionResult.getResponse().getContentAsString(), "accessToken");
		assertTrue(sessionResult.getResponse().getContentAsString().contains("\"phoneVerifiedAt\":null"));
		String authorization = "Bearer " + token;
		mockMvc.perform(post("/api/v1/auth/otp/sessions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"challengeId\":\"" + challengeId + "\",\"code\":\"" + code + "\"}"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/v1/me").header("Authorization", authorization))
				.andExpect(status().isOk()).andExpect(jsonPath("$.phoneE164").value(phone))
				.andExpect(jsonPath("$.roles[0]").value("DRIVER"));
		mockMvc.perform(put("/api/v1/me").header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"displayName\":\"A ChargeShare Driver\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("A ChargeShare Driver"));
		mockMvc.perform(post("/api/v1/me/vehicles").header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"vehicleModelYearId\":\"00000000-0000-0000-0000-000000000101\",\"label\":\"Daily EV\"}"))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.model").value("Test EV"))
				.andExpect(jsonPath("$.variant").value("Long Range"));
		mockMvc.perform(get("/api/v1/me/vehicles").header("Authorization", authorization))
				.andExpect(status().isOk()).andExpect(jsonPath("$[0].label").value("Daily EV"));
		mockMvc.perform(post("/api/v1/me/vehicles/manual").header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"manufacturer":"Ather Energy","model":"450X","vehicleCategory":"TWO_WHEELER",
						 "chargerConnectorType":"Proprietary","maximumAcChargingKw":1.5,"maximumDcChargingKw":null,
						 "chargingNotes":"User entered; needs a manufacturer source"}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.model").value("450X"))
				.andExpect(jsonPath("$.vehicleCategory").value("TWO_WHEELER"))
				.andExpect(jsonPath("$.catalogueStatus").value("UNVERIFIED"))
				.andExpect(jsonPath("$.chargerConnectorType").value("Proprietary"))
				.andExpect(jsonPath("$.maximumAcChargingKw").value(1.5));
		mockMvc.perform(get("/api/v1/me/vehicles").header("Authorization", authorization))
				.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
		mockMvc.perform(post("/api/v1/me/listings").header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"title":"Home charger","manualChargerDescription":"Wall mounted unit, label unreadable",
						 "latitude":17.385,"longitude":78.4867,"privateAddress":"Exact private address",
						 "pricePerHourPaise":5000,"physicalChargerConfirmed":true,
						 "safetyRequirementsAcknowledged":true}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.verificationStatus").value("PENDING_REVIEW"))
				.andExpect(jsonPath("$.listingStatus").value("PAUSED"))
				.andExpect(jsonPath("$.approximateLatitude").value(17.39))
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.privateAddress").doesNotExist());
		mockMvc.perform(get("/api/v1/me/listings").header("Authorization", authorization))
				.andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Home charger"));
		mockMvc.perform(post("/api/v1/me/listings").header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"title":"Unsafe submission","manualChargerDescription":"Unknown unit",
						 "latitude":17.385,"longitude":78.4867,"privateAddress":"Private",
						 "pricePerHourPaise":5000,"physicalChargerConfirmed":false,
						 "safetyRequirementsAcknowledged":true}
						"""))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/api/v1/me/sessions/revoke-current").header("Authorization", authorization))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/v1/me").header("Authorization", authorization)).andExpect(status().isUnauthorized());
	}

	@Test
	void refreshTokensRotateAndReuseRevokesTheWholeSession() throws Exception {
		String phone = "+919876500004";
		MvcResult challenge = mockMvc.perform(post("/api/v1/auth/otp/challenges")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"phoneE164\":\"" + phone + "\"}"))
				.andExpect(status().isOk()).andReturn();
		String challengeJson = challenge.getResponse().getContentAsString();
		MvcResult signedIn = mockMvc.perform(post("/api/v1/auth/otp/sessions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"challengeId\":\"" + jsonString(challengeJson, "challengeId") + "\",\"code\":\"" +
					jsonString(challengeJson, "developmentCode") + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.refreshToken").isNotEmpty())
				.andReturn();
		String signedInJson = signedIn.getResponse().getContentAsString();
		String oldAccessToken = jsonString(signedInJson, "accessToken");
		String oldRefreshToken = jsonString(signedInJson, "refreshToken");
		assertTrue(oldAccessToken.chars().filter(ch -> ch == '.').count() == 2, "Access token must be a signed JWT");

		MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"" + oldRefreshToken + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String refreshed = refreshResult.getResponse().getContentAsString();
		String newAccessToken = jsonString(refreshed, "accessToken");
		String newRefreshToken = jsonString(refreshed, "refreshToken");
		assertNotEquals(oldAccessToken, newAccessToken);
		assertNotEquals(oldRefreshToken, newRefreshToken);
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + oldAccessToken))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + newAccessToken))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"" + oldRefreshToken + "\"}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + newAccessToken))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/auth/refresh")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"" + newRefreshToken + "\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void revokeAllSessionsInvalidatesAccessAndRefreshTokens() throws Exception {
		MvcResult challenge = mockMvc.perform(post("/api/v1/auth/otp/challenges")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"phoneE164\":\"+919876500005\"}"))
				.andExpect(status().isOk()).andReturn();
		String challengeJson = challenge.getResponse().getContentAsString();
		MvcResult signedIn = mockMvc.perform(post("/api/v1/auth/otp/sessions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"challengeId\":\"" + jsonString(challengeJson, "challengeId") + "\",\"code\":\"" +
					jsonString(challengeJson, "developmentCode") + "\"}"))
				.andExpect(status().isOk()).andReturn();
		String signedInJson = signedIn.getResponse().getContentAsString();
		String accessToken = jsonString(signedInJson, "accessToken");
		String refreshToken = jsonString(signedInJson, "refreshToken");
		mockMvc.perform(post("/api/v1/me/sessions/revoke-all").header("Authorization", "Bearer " + accessToken))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + accessToken))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"" + refreshToken + "\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void otpChallengeLocksAfterFiveIncorrectAttempts() throws Exception {
		MvcResult start = mockMvc.perform(post("/api/v1/auth/otp/challenges")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"phoneE164\":\"+919876500003\"}"))
				.andExpect(status().isOk()).andReturn();
		String json = start.getResponse().getContentAsString();
		String challengeId = jsonString(json, "challengeId");
		String code = jsonString(json, "developmentCode");
		String wrongCode = "000000".equals(code) ? "000001" : "000000";
		for (int attempt = 0; attempt < 5; attempt++) {
			mockMvc.perform(post("/api/v1/auth/otp/sessions")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"challengeId\":\"" + challengeId + "\",\"code\":\"" + wrongCode + "\"}"))
					.andExpect(status().isUnauthorized());
		}
		mockMvc.perform(post("/api/v1/auth/otp/sessions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"challengeId\":\"" + challengeId + "\",\"code\":\"" + code + "\"}"))
				.andExpect(status().isUnauthorized());
	}

	private static String jsonString(String json, String key) {
		var matcher = java.util.regex.Pattern.compile("\\\"" + key + "\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").matcher(json);
		if (!matcher.find()) throw new AssertionError("Missing JSON string property: " + key);
		return matcher.group(1);
	}
}
