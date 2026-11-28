package in.chargeshare.api.config;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class ApiRateLimitFilter extends OncePerRequestFilter {
	private static final int MAX_CLIENT_BUCKETS = 20_000;
	private final int apiLimit;
	private final int otpStartLimit;
	private final int otpVerifyLimit;
	private final Duration window;
	private final Clock clock;
	private final Map<String, Window> windows = new LinkedHashMap<>(256, 0.75f, true);

	@Autowired
	public ApiRateLimitFilter(
			@Value("${chargeshare.rate-limit.api-per-minute:120}") int apiLimit,
			@Value("${chargeshare.rate-limit.otp-start-per-minute:5}") int otpStartLimit,
			@Value("${chargeshare.rate-limit.otp-verify-per-minute:10}") int otpVerifyLimit,
			@Value("${chargeshare.rate-limit.window-seconds:60}") long windowSeconds) {
		this(apiLimit, otpStartLimit, otpVerifyLimit, Duration.ofSeconds(windowSeconds), Clock.systemUTC());
	}

	ApiRateLimitFilter(int apiLimit, int otpStartLimit, int otpVerifyLimit,
			Duration window, Clock clock) {
		if (apiLimit < 1 || otpStartLimit < 1 || otpVerifyLimit < 1 || window.isZero() || window.isNegative())
			throw new IllegalArgumentException("Rate limits and window must be positive");
		this.apiLimit = apiLimit;
		this.otpStartLimit = otpStartLimit;
		this.otpVerifyLimit = otpVerifyLimit;
		this.window = window;
		this.clock = clock;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String path = request.getRequestURI();
		if (!path.startsWith("/api/") || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
			chain.doFilter(request, response);
			return;
		}
		int limit = path.equals("/api/v1/auth/otp/challenges") ? otpStartLimit
				: path.equals("/api/v1/auth/otp/sessions") ? otpVerifyLimit : apiLimit;
		String key = request.getRemoteAddr() + "|" + rateClass(path);
		RateDecision decision = acquire(key, limit);
		response.setHeader("RateLimit-Limit", Integer.toString(limit));
		response.setHeader("RateLimit-Remaining", Integer.toString(decision.remaining()));
		if (!decision.allowed()) {
			response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
			response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			ApiErrorWriter.write(response, ApiExceptionHandler.body(HttpStatus.TOO_MANY_REQUESTS,
				"Request rate limit exceeded", request, Map.of()));
			return;
		}
		chain.doFilter(request, response);
	}

	private synchronized RateDecision acquire(String key, int limit) {
		long now = clock.millis();
		Window current = windows.get(key);
		if (current == null || now - current.startedAtMillis() >= window.toMillis()) {
			current = new Window(now, 0);
			windows.put(key, current);
		}
		if (current.count() >= limit) {
			long remainingMillis = Math.max(1, window.toMillis() - (now - current.startedAtMillis()));
			return new RateDecision(false, 0, Math.max(1, (remainingMillis + 999) / 1000));
		}
		windows.put(key, new Window(current.startedAtMillis(), current.count() + 1));
		if (windows.size() > MAX_CLIENT_BUCKETS) evictExpired(now);
		if (windows.size() > MAX_CLIENT_BUCKETS) windows.remove(windows.keySet().iterator().next());
		return new RateDecision(true, limit - current.count() - 1, 0);
	}

	private void evictExpired(long now) {
		Iterator<Window> iterator = windows.values().iterator();
		while (iterator.hasNext()) if (now - iterator.next().startedAtMillis() >= window.toMillis()) iterator.remove();
	}

	private static String rateClass(String path) {
		if (path.equals("/api/v1/auth/otp/challenges")) return "otp-start";
		if (path.equals("/api/v1/auth/otp/sessions")) return "otp-verify";
		if (path.equals("/api/v1/auth/refresh")) return "refresh";
		return "api";
	}

	record Window(long startedAtMillis, int count) {}
	record RateDecision(boolean allowed, int remaining, long retryAfterSeconds) {}
}
