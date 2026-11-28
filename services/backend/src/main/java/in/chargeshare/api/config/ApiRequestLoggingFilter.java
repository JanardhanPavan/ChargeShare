package in.chargeshare.api.config;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiRequestLoggingFilter extends OncePerRequestFilter {
	public static final String REQUEST_ID_ATTRIBUTE = ApiRequestLoggingFilter.class.getName() + ".requestId";
	private static final Logger log = LoggerFactory.getLogger(ApiRequestLoggingFilter.class);

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String requestId = UUID.randomUUID().toString();
		request.setAttribute(REQUEST_ID_ATTRIBUTE, requestId);
		response.setHeader("X-Request-Id", requestId);
		MDC.put("requestId", requestId);
		long started = System.nanoTime();
		try {
			chain.doFilter(request, response);
		} finally {
			long elapsedMs = (System.nanoTime() - started) / 1_000_000;
			log.atInfo().addKeyValue("event", "http_request")
				.addKeyValue("method", request.getMethod())
				.addKeyValue("path", request.getRequestURI())
				.addKeyValue("status", response.getStatus())
				.addKeyValue("duration_ms", elapsedMs)
				.log("HTTP request completed");
			MDC.remove("requestId");
		}
	}
}
