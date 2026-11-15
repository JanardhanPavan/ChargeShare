package in.chargeshare.api.auth;

import java.util.List;
import java.util.UUID;

public record ChargeSharePrincipal(UUID userId, UUID sessionId, String phoneE164, String displayName, List<String> roles) {
}
