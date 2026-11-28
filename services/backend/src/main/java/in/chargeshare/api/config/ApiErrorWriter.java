package in.chargeshare.api.config;

import java.io.IOException;
import java.util.Map;

import jakarta.servlet.http.HttpServletResponse;

public final class ApiErrorWriter {
	private ApiErrorWriter() {}

	public static void write(HttpServletResponse response, ApiErrorResponse body) throws IOException {
		response.setCharacterEncoding(java.nio.charset.StandardCharsets.UTF_8.name());
		StringBuilder json = new StringBuilder(256).append("{\"timestamp\":").append(quote(body.timestamp().toString()))
			.append(",\"status\":").append(body.status())
			.append(",\"error\":").append(quote(body.error()))
			.append(",\"detail\":").append(quote(body.detail()))
			.append(",\"path\":").append(quote(body.path()))
			.append(",\"requestId\":").append(quote(body.requestId()))
			.append(",\"validationErrors\":{");
		boolean first = true;
		for (Map.Entry<String, String> entry : body.validationErrors().entrySet()) {
			if (!first) json.append(',');
			first = false;
			json.append(quote(entry.getKey())).append(':').append(quote(entry.getValue()));
		}
		response.getWriter().write(json.append("}}").toString());
	}

	private static String quote(String value) {
		StringBuilder escaped = new StringBuilder(value.length() + 2).append('"');
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
				case '"' -> escaped.append("\\\"");
				case '\\' -> escaped.append("\\\\");
				case '\b' -> escaped.append("\\b");
				case '\f' -> escaped.append("\\f");
				case '\n' -> escaped.append("\\n");
				case '\r' -> escaped.append("\\r");
				case '\t' -> escaped.append("\\t");
				default -> { if (c < 0x20) escaped.append(String.format("\\u%04x", (int) c)); else escaped.append(c); }
			}
		}
		return escaped.append('"').toString();
	}
}
