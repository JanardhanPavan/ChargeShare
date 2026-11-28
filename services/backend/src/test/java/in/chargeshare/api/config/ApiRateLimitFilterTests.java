package in.chargeshare.api.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

class ApiRateLimitFilterTests {
	@Test
	void rejectsRequestsOverLimitWithRetryAndStructuredError() throws Exception {
		ApiRateLimitFilter filter = new ApiRateLimitFilter(2, 1, 1,
				Duration.ofSeconds(60), Clock.fixed(Instant.parse("2026-11-28T00:00:00Z"), ZoneId.of("UTC")));
		assertRequest(filter, "192.0.2.10", 200);
		assertRequest(filter, "192.0.2.10", 200);
		MockHttpServletRequest third = request("192.0.2.10");
		MockHttpServletResponse blocked = new MockHttpServletResponse();
		filter.doFilter(third, blocked, new MockFilterChain());
		assertEquals(429, blocked.getStatus());
		assertEquals("60", blocked.getHeader("Retry-After"));
		assertEquals("2", blocked.getHeader("RateLimit-Limit"));
		assertTrue(blocked.getContentAsString().contains("\"detail\":\"Request rate limit exceeded\""));
		assertTrue(blocked.getContentAsString().contains("\"status\":429"));
		assertRequest(filter, "192.0.2.11", 200);
		MockHttpServletRequest otpStart = new MockHttpServletRequest("POST", "/api/v1/auth/otp/challenges");
		otpStart.setRemoteAddr("192.0.2.12");
		MockHttpServletResponse otpAllowed = new MockHttpServletResponse();
		filter.doFilter(otpStart, otpAllowed, new MockFilterChain());
		assertEquals(200, otpAllowed.getStatus());
		MockHttpServletRequest otpBlocked = new MockHttpServletRequest("POST", "/api/v1/auth/otp/challenges");
		otpBlocked.setRemoteAddr("192.0.2.12");
		MockHttpServletResponse otpRejected = new MockHttpServletResponse();
		filter.doFilter(otpBlocked, otpRejected, new MockFilterChain());
		assertEquals(429, otpRejected.getStatus(), "OTP challenge endpoints use their stricter dedicated limit");
	}

	private static void assertRequest(ApiRateLimitFilter filter, String remoteAddress, int expectedStatus) throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request(remoteAddress), response, new MockFilterChain());
		assertEquals(expectedStatus, response.getStatus());
	}

	private static MockHttpServletRequest request(String remoteAddress) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/catalogue/connectors");
		request.setRemoteAddr(remoteAddress);
		return request;
	}
}
