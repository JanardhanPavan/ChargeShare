package in.chargeshare.api.booking;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.booking.BookingDtos.*;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/v1/me")
public class BookingController {
	private final BookingService bookings;

	public BookingController(BookingService bookings) { this.bookings = bookings; }

	@PostMapping("/bookings")
	public ResponseEntity<CreateBookingResult> create(@AuthenticationPrincipal ChargeSharePrincipal driver,
			@RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody CreateBookingRequest request) {
		CreateBookingResult result = bookings.create(driver, idempotencyKey, request);
		return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(result);
	}

	@GetMapping("/bookings")
	public List<BookingResponse> driverHistory(@AuthenticationPrincipal ChargeSharePrincipal driver) {
		return bookings.driverHistory(driver);
	}

	@GetMapping("/bookings/{id}")
	public BookingResponse get(@AuthenticationPrincipal ChargeSharePrincipal participant, @PathVariable UUID id) {
		return bookings.getForParticipant(participant, id);
	}

	@PostMapping("/bookings/{id}/cancel")
	public BookingResponse cancel(@AuthenticationPrincipal ChargeSharePrincipal driver, @PathVariable UUID id) {
		return bookings.cancel(driver, id);
	}

	@PostMapping("/bookings/{id}/session-confirmations")
	public BookingResponse confirmSession(@AuthenticationPrincipal ChargeSharePrincipal participant, @PathVariable UUID id,
			@Valid @RequestBody SessionConfirmationRequest request) {
		return bookings.confirmSession(participant, id, request);
	}

	@PostMapping("/bookings/{id}/review")
	public ResponseEntity<ReviewResponse> review(@AuthenticationPrincipal ChargeSharePrincipal driver, @PathVariable UUID id,
			@Valid @RequestBody CreateReviewRequest request) {
		var result = bookings.review(driver, id, request);
		return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(result.review());
	}

	@GetMapping("/bookings/{id}/events")
	public List<BookingEventResponse> events(@AuthenticationPrincipal ChargeSharePrincipal participant, @PathVariable UUID id) {
		return bookings.events(participant, id);
	}

	@GetMapping("/owner-bookings")
	public List<BookingResponse> ownerHistory(@AuthenticationPrincipal ChargeSharePrincipal owner) {
		return bookings.ownerHistory(owner);
	}

	@PutMapping("/owner-bookings/{id}/decision")
	public BookingResponse ownerDecision(@AuthenticationPrincipal ChargeSharePrincipal owner, @PathVariable UUID id,
			@Valid @RequestBody OwnerDecisionRequest request) {
		return bookings.ownerDecision(owner, id, request);
	}
}
