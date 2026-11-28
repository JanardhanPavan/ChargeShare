package in.chargeshare.api.config;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;

import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiErrorResponse> invalidBody(MethodArgumentNotValidException ex, HttpServletRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) errors.putIfAbsent(error.getField(), error.getDefaultMessage());
		return response(HttpStatus.BAD_REQUEST, "Request validation failed", request, errors);
	}

	@ExceptionHandler({HandlerMethodValidationException.class, ConstraintViolationException.class})
	ResponseEntity<ApiErrorResponse> invalidParameters(Exception ex, HttpServletRequest request) {
		return response(HttpStatus.BAD_REQUEST, "Request parameters are invalid", request, Map.of());
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<ApiErrorResponse> unreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
		return response(HttpStatus.BAD_REQUEST, "Request body is missing or malformed", request, Map.of());
	}

	@ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
	ResponseEntity<ApiErrorResponse> invalidParameter(Exception ex, HttpServletRequest request) {
		return response(HttpStatus.BAD_REQUEST, "A required request parameter is missing or invalid", request, Map.of());
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	ResponseEntity<ApiErrorResponse> unsupportedMethod(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
		return response(HttpStatus.METHOD_NOT_ALLOWED, "The HTTP method is not supported for this resource", request, Map.of());
	}

	@ExceptionHandler(ResponseStatusException.class)
	ResponseEntity<ApiErrorResponse> statusException(ResponseStatusException ex, HttpServletRequest request) {
		HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
		String detail = ex.getReason() == null ? status.getReasonPhrase() : ex.getReason();
		return response(status, detail, request, Map.of());
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<ApiErrorResponse> missingRoute(NoResourceFoundException ex, HttpServletRequest request) {
		return response(HttpStatus.NOT_FOUND, "The requested resource was not found", request, Map.of());
	}

	@ExceptionHandler(ErrorResponseException.class)
	ResponseEntity<ApiErrorResponse> frameworkError(ErrorResponseException ex, HttpServletRequest request) {
		HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
		return response(status, status.is4xxClientError() ? status.getReasonPhrase() : "Request failed", request, Map.of());
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiErrorResponse> unexpected(Exception ex, HttpServletRequest request) {
		log.atError().addKeyValue("event", "unhandled_api_exception")
			.addKeyValue("request_id", request.getAttribute(ApiRequestLoggingFilter.REQUEST_ID_ATTRIBUTE))
			.addKeyValue("exception_type", ex.getClass().getName()).log("Unhandled API exception");
		return response(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", request, Map.of());
	}

	public static ApiErrorResponse body(HttpStatus status, String detail, HttpServletRequest request, Map<String, String> errors) {
		Object id = request.getAttribute(ApiRequestLoggingFilter.REQUEST_ID_ATTRIBUTE);
		return new ApiErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), detail,
			request.getRequestURI(), id == null ? "unknown" : id.toString(), errors);
	}

	private static ResponseEntity<ApiErrorResponse> response(HttpStatus status, String detail,
			HttpServletRequest request, Map<String, String> errors) {
		return ResponseEntity.status(status).body(body(status, detail, request, errors));
	}
}
