package in.chargeshare.api.payment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.POST;

class RazorpaySandboxClientTests {
	private static final String KEY_SECRET = "test-only-razorpay-api-secret";
	private static final String WEBHOOK_SECRET = "test-only-razorpay-webhook-secret";

	@Test
	void requiresTestKeyAndServerSecretsBeforeClientCanBeCreated() {
		assertThrows(IllegalStateException.class, () -> new RazorpaySandboxClient(RestClient.builder(),
				"rzp_live_never-enable", KEY_SECRET, WEBHOOK_SECRET));
		assertThrows(IllegalStateException.class, () -> new RazorpaySandboxClient(RestClient.builder(),
				"rzp_test_example", "", WEBHOOK_SECRET));
	}

	@Test
	void verifiesCheckoutAndRawWebhookSignaturesWithoutChangingTheBody() {
		var client = new RazorpaySandboxClient(RestClient.builder(), "rzp_test_example", KEY_SECRET, WEBHOOK_SECRET);
		String checkoutSignature = hmac(KEY_SECRET, "order_server_trusted|pay_example".getBytes(StandardCharsets.UTF_8));
		assertTrue(client.verifyCheckoutSignature("order_server_trusted", "pay_example", checkoutSignature));
		assertFalse(client.verifyCheckoutSignature("order_client_substituted", "pay_example", checkoutSignature));

		byte[] rawBody = "{ \"event\": \"payment.captured\" }".getBytes(StandardCharsets.UTF_8);
		String webhookSignature = hmac(WEBHOOK_SECRET, rawBody);
		assertTrue(client.verifyWebhookSignature(rawBody, webhookSignature));
		assertFalse(client.verifyWebhookSignature("{\"event\":\"payment.captured\"}".getBytes(StandardCharsets.UTF_8), webhookSignature));
	}

	@Test
	void testOrderValidationRequiresAnInrAmountAndAttemptReceipt() {
		var client = new RazorpaySandboxClient(RestClient.builder(), "rzp_test_example", KEY_SECRET, WEBHOOK_SECRET);
		assertThrows(IllegalArgumentException.class, () -> client.createOrder(99, "INR", UUID.randomUUID()));
		assertThrows(IllegalArgumentException.class, () -> client.createOrder(100, "USD", UUID.randomUUID()));
	}

	@Test
	void createsSandboxOrderUsingServerBasicAuthAndNeverReturnsTheSecret() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		UUID paymentAttemptId = UUID.fromString("00000000-0000-0000-0000-000000000911");
		server.expect(requestTo("https://api.razorpay.com/v1/orders"))
			.andExpect(method(POST))
			.andExpect(header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
					("rzp_test_example:" + KEY_SECRET).getBytes(StandardCharsets.UTF_8))))
			.andExpect(content().json("""
				{"amount":500,"currency":"INR","receipt":"cs_00000000000000000000000000000911"}
				""", true))
			.andRespond(withSuccess("""
				{"id":"order_test_123","amount":500,"currency":"INR"}
				""", MediaType.APPLICATION_JSON));

		var client = new RazorpaySandboxClient(builder, "rzp_test_example", KEY_SECRET, WEBHOOK_SECRET);
		var order = client.createOrder(500, "INR", paymentAttemptId);
		assertTrue(order.orderId().equals("order_test_123"));
		assertTrue(order.keyId().equals("rzp_test_example"));
		assertFalse(order.toString().contains(KEY_SECRET));
		server.verify();
	}

	private static String hmac(String secret, byte[] message) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(message));
		} catch (java.security.GeneralSecurityException impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}
