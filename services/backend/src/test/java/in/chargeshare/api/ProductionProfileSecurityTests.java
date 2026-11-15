package in.chargeshare.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:chargeshare_production_profile;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=none",
		"spring.flyway.enabled=false",
		"chargeshare.cors.allowed-origins=https://app.chargeshare.example",
		"chargeshare.auth.development-otp-enabled=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("production")
class ProductionProfileSecurityTests {
	@Autowired
	private MockMvc mockMvc;

	@Test
	void developmentOtpStaysDisabledOutsideDevAndTestProfiles() throws Exception {
		mockMvc.perform(post("/api/v1/auth/otp/challenges")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"phoneE164\":\"+919876500002\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void mockPaymentFlowsAreNotRegisteredInProductionProfile() throws Exception {
		mockMvc.perform(post("/api/v1/payments/webhooks/mock")
				.contentType(MediaType.APPLICATION_JSON)
				.header("X-Payment-Signature", "0".repeat(64))
				.content("{}"))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/v1/me/bookings/00000000-0000-0000-0000-000000000903/payments")
				.header("Idempotency-Key", "pay-production-0001"))
				.andExpect(status().isUnauthorized());
	}
}
