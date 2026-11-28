package in.chargeshare.api.support;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import in.chargeshare.api.auth.ChargeSharePrincipal;
import in.chargeshare.api.support.SupportDtos.*;

@RestController
@SecurityRequirement(name = "bearerAuth")
public class SupportController {
	private final SupportService support;

	public SupportController(SupportService support) { this.support = support; }

	@GetMapping("/api/v1/me/support-tickets")
	public List<TicketSummary> mine(@AuthenticationPrincipal ChargeSharePrincipal user) { return support.mine(user); }

	@PostMapping("/api/v1/me/support-tickets")
	@ResponseStatus(HttpStatus.CREATED)
	public TicketDetail create(@AuthenticationPrincipal ChargeSharePrincipal user, @Valid @RequestBody CreateTicketRequest request) {
		return support.create(user, request);
	}

	@GetMapping("/api/v1/me/support-tickets/{ticketId}")
	public TicketDetail get(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID ticketId) {
		return support.detail(user, ticketId);
	}

	@PostMapping("/api/v1/me/support-tickets/{ticketId}/messages")
	public TicketDetail userMessage(@AuthenticationPrincipal ChargeSharePrincipal user, @PathVariable UUID ticketId,
			@Valid @RequestBody MessageRequest request) {
		return support.addUserMessage(user, ticketId, request);
	}

	@GetMapping("/api/v1/admin/support-tickets/queue")
	public List<TicketSummary> queue(@AuthenticationPrincipal ChargeSharePrincipal staff) { return support.queue(staff); }

	@PostMapping("/api/v1/admin/support-tickets/{ticketId}/messages")
	public TicketDetail staffMessage(@AuthenticationPrincipal ChargeSharePrincipal staff, @PathVariable UUID ticketId,
			@Valid @RequestBody MessageRequest request) {
		return support.addStaffMessage(staff, ticketId, request);
	}

	@PutMapping("/api/v1/admin/support-tickets/{ticketId}/status")
	public TicketDetail updateStatus(@AuthenticationPrincipal ChargeSharePrincipal staff, @PathVariable UUID ticketId,
			@Valid @RequestBody StatusRequest request) {
		return support.updateStatus(staff, ticketId, request);
	}
}
