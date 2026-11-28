package in.chargeshare.api.payment;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.context.annotation.Profile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.payment.PaymentDtos.PaymentResponse;
import in.chargeshare.api.payment.PaymentDtos.ProviderEventResult;
import in.chargeshare.api.payment.PaymentDtos.ProviderPaymentEvent;

@RestController
@Profile("!production & (dev | test)")
@ConditionalOnProperty(prefix = "chargeshare.payments.mock", name = "enabled", havingValue = "true")
public class PaymentController {
	private final PaymentService payments;

	public PaymentController(PaymentService payments) { this.payments = payments; }

	@PostMapping("/api/v1/me/bookings/{bookingId}/payments")
	public ResponseEntity<PaymentResponse> initiate(@AuthenticationPrincipal ChargeSharePrincipal driver,
			@PathVariable UUID bookingId, @RequestHeader("Idempotency-Key") String idempotencyKey) {
		PaymentResponse payment = payments.initiate(driver, bookingId, idempotencyKey);
		return ResponseEntity.status(payment.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(payment);
	}

	@GetMapping("/api/v1/me/payments/{paymentId}")
	public PaymentResponse status(@AuthenticationPrincipal ChargeSharePrincipal driver, @PathVariable UUID paymentId) {
		return payments.getForDriver(driver, paymentId);
	}

	@PostMapping("/api/v1/me/payments/{paymentId}/simulate-success")
	public PaymentResponse simulateSuccess(@AuthenticationPrincipal ChargeSharePrincipal driver, @PathVariable UUID paymentId) {
		return payments.simulateSuccess(driver, paymentId);
	}

	@PostMapping("/api/v1/payments/webhooks/mock")
	public ProviderEventResult mockWebhook(@Valid @RequestBody ProviderPaymentEvent event,
			@RequestHeader("X-Payment-Signature") String signature) {
		return payments.applyProviderEvent(event, signature);
	}
}
