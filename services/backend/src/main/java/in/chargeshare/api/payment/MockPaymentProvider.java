package in.chargeshare.api.payment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.annotation.Profile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import in.chargeshare.api.payment.PaymentDtos.ProviderPaymentEvent;

@Component
@Profile("!production & (dev | test)")
@ConditionalOnProperty(prefix = "chargeshare.payments.mock", name = "enabled", havingValue = "true")
public class MockPaymentProvider implements PaymentProvider {
	private final byte[] secret;

	public MockPaymentProvider(@Value("${chargeshare.payments.mock.webhook-secret}") String secret) {
		this.secret = secret.getBytes(StandardCharsets.UTF_8);
		if (this.secret.length < 32) throw new IllegalArgumentException("Mock payment HMAC secret must contain at least 32 bytes");
	}

	@Override
	public String name() { return "MOCK"; }

	@Override
	public String createPaymentReference(UUID paymentAttemptId) {
		return "mock_" + paymentAttemptId.toString().replace("-", "");
	}

	@Override
	public boolean verifyCallback(ProviderPaymentEvent event, String signature) {
		if (event == null || event.eventId() == null || event.paymentAttemptId() == null ||
			event.providerPaymentReference() == null || event.currency() == null || event.outcome() == null ||
			signature == null || !signature.matches("[0-9a-f]{64}")) return false;
		try {
			byte[] expected = hmac(canonical(event));
			byte[] supplied = HexFormat.of().parseHex(signature);
			return MessageDigest.isEqual(expected, supplied);
		} catch (RuntimeException error) {
			return false;
		}
	}

	public String sign(ProviderPaymentEvent event) {
		return HexFormat.of().formatHex(hmac(canonical(event)));
	}

	public ProviderPaymentEvent simulatedSuccess(UUID paymentId, String reference, long amountPaise) {
		return new ProviderPaymentEvent("mock_event_" + UUID.randomUUID(), paymentId, reference, amountPaise, "INR", "CAPTURED");
	}

	private byte[] hmac(String payload) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret, "HmacSHA256"));
			return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
		} catch (java.security.GeneralSecurityException impossible) {
			throw new IllegalStateException("HMAC-SHA256 is unavailable", impossible);
		}
	}

	private static String canonical(ProviderPaymentEvent event) {
		return part(event.eventId()) + part(event.paymentAttemptId().toString()) + part(event.providerPaymentReference()) +
			part(Long.toString(event.amountPaise())) + part(event.currency()) + part(event.outcome());
	}

	private static String part(String value) { return value.length() + ":" + value; }
}
