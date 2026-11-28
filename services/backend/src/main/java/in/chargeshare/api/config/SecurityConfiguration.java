package in.chargeshare.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.Arrays;
import java.util.List;

import in.chargeshare.api.auth.BearerSessionFilter;
import in.chargeshare.api.auth.SessionRepository;

@Configuration
public class SecurityConfiguration {

	@Bean
	PasswordEncoder otpPasswordEncoder() {
		return new BCryptPasswordEncoder(10);
	}

	@Bean
	CorsConfigurationSource apiCorsConfiguration(@Value("${chargeshare.cors.allowed-origins}") String allowedOrigins) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(origin -> !origin.isEmpty()).toList());
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Payment-Signature", "X-Request-Id"));
		configuration.setExposedHeaders(List.of("X-Request-Id", "RateLimit-Limit", "RateLimit-Remaining", "Retry-After"));
		configuration.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", configuration);
		return source;
	}

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, SessionRepository sessions, CorsConfigurationSource apiCorsConfiguration,
			@Value("${chargeshare.api-docs.public:false}") boolean publicApiDocs) throws Exception {
		AuthenticationEntryPoint unauthorized = (jakarta.servlet.http.HttpServletRequest request, HttpServletResponse response,
				org.springframework.security.core.AuthenticationException exception) -> {
			response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			ApiErrorWriter.write(response, ApiExceptionHandler.body(HttpStatus.UNAUTHORIZED,
				"Authentication is required or the session is invalid", request, java.util.Map.of()));
		};
		AccessDeniedHandler forbidden = (jakarta.servlet.http.HttpServletRequest request, HttpServletResponse response,
				org.springframework.security.access.AccessDeniedException exception) -> {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			ApiErrorWriter.write(response, ApiExceptionHandler.body(HttpStatus.FORBIDDEN,
				"You are not allowed to perform this action", request, java.util.Map.of()));
		};
		return http
				.csrf(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.cors(cors -> cors.configurationSource(apiCorsConfiguration))
				.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
				.addFilterBefore(new BearerSessionFilter(sessions), UsernamePasswordAuthenticationFilter.class)
				.authorizeHttpRequests(authorize -> {
						authorize.requestMatchers("/api/v1/health", "/actuator/health", "/actuator/health/**", "/livez", "/readyz").permitAll();
						if (publicApiDocs) authorize.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
					authorize
						.requestMatchers(HttpMethod.POST, "/api/v1/payments/webhooks/mock").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/v1/auth/otp/**").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/v1/auth/refresh").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/v1/catalogue/**", "/api/v1/compatibility/**", "/api/v1/discovery/**", "/api/v1/listings/**").permitAll()
						.anyRequest().authenticated();
				})
				.build();
	}
}
