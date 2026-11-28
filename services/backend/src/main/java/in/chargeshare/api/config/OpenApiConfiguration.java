package in.chargeshare.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfiguration {
	@Bean
	OpenAPI chargeShareOpenApi() {
		return new OpenAPI()
			.info(new Info().title("ChargeShare API").version("v1")
				.description("REST API for EV charger discovery, bookings, sessions, and host listings. " +
					"Development OTP and simulated payment routes are profile-gated and do not verify identity or move money.")
				.contact(new Contact().name("ChargeShare")))
			.components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
				.type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
	}
}
