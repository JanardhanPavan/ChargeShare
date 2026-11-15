package in.chargeshare.api.payment;

import java.util.UUID;

import in.chargeshare.api.payment.PaymentDtos.ProviderPaymentEvent;

public interface PaymentProvider {
	String name();
	String createPaymentReference(UUID paymentAttemptId);
	boolean verifyCallback(ProviderPaymentEvent event, String signature);
}
