package in.chargeshare.api.config;

import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class DevelopmentTomcatConfiguration {
	@Bean
	WebServerFactoryCustomizer<TomcatServletWebServerFactory> developmentTomcatConnector() {
		return factory -> factory.setProtocol("org.apache.coyote.http11.Http11Nio2Protocol");
	}
}
