package in.chargeshare.api;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.datasource.url=jdbc:h2:mem:chargeshare_production_profile;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=none",
		"spring.flyway.enabled=false",
		"chargeshare.cors.allowed-origins=https://app.chargeshare.example",
		"chargeshare.auth.development-otp-enabled=true",
		"chargeshare.auth.jwt.secret=test-only-jwt-signing-secret-not-for-deployment"
})
@ActiveProfiles("production")
class ProductionProfileSecurityTests {
	@Autowired
	private Environment environment;

	@Test
	void developmentOtpStaysUnavailableOutsideDevAndTestProfiles() throws Exception {
		assertClientError(post("/api/v1/auth/otp/challenges", "{\"phoneE164\":\"+919876500002\"}"),
				"Production must not expose development OTP");
	}

	@Test
	void mockPaymentFlowsAreUnavailableInProductionProfile() throws Exception {
		assertClientError(post("/api/v1/payments/webhooks/mock", "{}"),
				"Production must not expose the mock payment webhook");
		assertClientError(post("/api/v1/me/bookings/00000000-0000-0000-0000-000000000903/payments", ""),
				"Production must not expose mock payment initiation");
	}

	@Test
	void apiDocumentationIsNotPublicInProductionProfile() throws Exception {
		assertClientError(get("/v3/api-docs"), "OpenAPI document must not be public in production");
		assertClientError(get("/swagger-ui.html"), "Swagger UI must not be public in production");
	}

	private int get(String path) throws Exception {
		String port = environment.getRequiredProperty("local.server.port");
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build();
		return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
	}

	private int post(String path, String body) throws Exception {
		String port = environment.getRequiredProperty("local.server.port");
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
		return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
	}

	private static void assertClientError(int statusCode, String message) {
		assertTrue(statusCode >= 400 && statusCode < 500, message + "; received HTTP " + statusCode);
	}
}
