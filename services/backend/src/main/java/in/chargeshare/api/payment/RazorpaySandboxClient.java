package in.chargeshare.api.payment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Server-only Razorpay Test Mode client. It cannot be created in the production profile. */
@Component
@Profile("!production & (dev | test)")
@ConditionalOnProperty(prefix = "chargeshare.payments.razorpay", name = "sandbox-enabled", havingValue = "true")
public class RazorpaySandboxClient {
	private final String keyId;
	private final byte[] keySecret;
	private final byte[] webhookSecret;
	private final RestClient restClient;

	public RazorpaySandboxClient(RestClient.Builder builder,
			@Value("${chargeshare.payments.razorpay.key-id:}") String keyId,
			@Value("${chargeshare.payments.razorpay.key-secret:}") String keySecret,
			@Value("${chargeshare.payments.razorpay.webhook-secret:}") String webhookSecret) {
		if (keyId == null || !keyId.startsWith("rzp_test_") || keySecret == null || keySecret.isBlank() ||
				webhookSecret == null || webhookSecret.isBlank()) {
			throw new IllegalStateException("Razorpay sandbox requires an rzp_test_ key ID, API secret, and webhook secret");
		}
		this.keyId = keyId;
		this.keySecret = keySecret.getBytes(StandardCharsets.UTF_8);
		this.webhookSecret = webhookSecret.getBytes(StandardCharsets.UTF_8);
		this.restClient = builder.baseUrl("https://api.razorpay.com")
			.defaultHeaders(headers -> headers.setBasicAuth(keyId, keySecret)).build();
	}

	public SandboxOrder createOrder(long amountPaise, String currency, UUID paymentAttemptId) {
		if (amountPaise < 100 || currency == null || !currency.matches("INR") || paymentAttemptId == null) {
			throw new IllegalArgumentException("Razorpay test orders require at least 100 INR paise and a payment attempt ID");
		}
		Map<?, ?> response = restClient.post().uri("/v1/orders")
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("amount", amountPaise, "currency", currency, "receipt", "cs_" + paymentAttemptId.toString().replace("-", "")))
			.retrieve().body(Map.class);
		if (response == null || !(response.get("id") instanceof String orderId) || orderId.isBlank() ||
				!(response.get("amount") instanceof Number returnedAmount) || returnedAmount.longValue() != amountPaise ||
				!currency.equals(response.get("currency"))) {
			throw new IllegalStateException("Razorpay returned an incomplete or mismatched test order");
		}
		return new SandboxOrder(orderId, amountPaise, currency, keyId);
	}

	public boolean verifyCheckoutSignature(String trustedOrderId, String paymentId, String signature) {
		if (trustedOrderId == null || paymentId == null || signature == null || !signature.matches("[0-9a-f]{64}")) return false;
		return constantTimeMatches(hmac(keySecret, (trustedOrderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8)), signature);
	}

	public boolean verifyWebhookSignature(byte[] rawBody, String signature) {
		if (rawBody == null || signature == null || !signature.matches("[0-9a-f]{64}")) return false;
		return constantTimeMatches(hmac(webhookSecret, rawBody), signature);
	}

	private static boolean constantTimeMatches(byte[] expected, String suppliedHex) {
		try { return MessageDigest.isEqual(expected, HexFormat.of().parseHex(suppliedHex)); }
		catch (IllegalArgumentException invalidHex) { return false; }
	}

	private static byte[] hmac(byte[] secret, byte[] payload) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret, "HmacSHA256"));
			return mac.doFinal(payload);
		} catch (java.security.GeneralSecurityException impossible) {
			throw new IllegalStateException("HMAC-SHA256 is unavailable", impossible);
		}
	}

	public record SandboxOrder(String orderId, long amountPaise, String currency, String keyId) {}
}
