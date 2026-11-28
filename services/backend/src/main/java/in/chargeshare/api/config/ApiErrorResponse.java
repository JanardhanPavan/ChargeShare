package in.chargeshare.api.config;

import java.time.Instant;
import java.util.Map;

public record ApiErrorResponse(Instant timestamp, int status, String error, String detail,
		String path, String requestId, Map<String, String> validationErrors) {}
