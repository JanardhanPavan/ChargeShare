# Architecture

## Shape
Start with a modular monolith. Backend owns identity, authorization, compatibility, listing visibility, availability, booking, prices, payment state, and audit. Clients cannot assert compatibility, ownership, role, or settlement. Provider interfaces isolate OTP/SMS, mapping, payments/payouts, and push. Use timeouts and bounded retries; persist recovery state. Add a queue only for a demonstrated workload.

```mermaid
flowchart LR
 M[React Native app] -->|HTTPS /api/v1| A[Spring Boot API]
 W[Restricted admin app] -->|HTTPS /api/v1| A
 A --> P[(PostgreSQL + PostGIS)]
 A -. cache and rate limits .-> R[(Redis)]
 A --> X[Provider adapters]
 X --> OTP[OTP / SMS]
 X --> MAP[Maps / routing]
 X --> PAY[Payment / payout]
 X --> PUSH[Push notifications]
```

## Boundaries
- `apps/mobile`: Expo React Native, TypeScript, navigation, design system, feature modules, secure session storage, API client.
- `apps/admin`: staff console with narrow permissions and audited actions.
- `services/backend`: Java/Spring Boot modules for identity, catalogue, compatibility, listings, discovery, booking, payments, notifications, support, admin, audit.
- `infrastructure`: local Compose and later deployment configuration.
- `docs`: contracts, decisions and runbooks.

## Data and consistency
PostgreSQL is authoritative; PostGIS indexes coordinates. Redis is optional acceleration, never booking/payment truth. Use UTC, decimal-safe currency amounts, UUIDs, migrations, constraints, explicit transitions and audit history. Prevent active booking overlap with a PostgreSQL range exclusion constraint or equivalent transactional locking; application-only checks are insufficient. Payment initiation is not confirmation: validate signed callbacks, deduplicate and reconcile delayed events. External side effects need a recovery/outbox strategy.

## Compatibility and discovery
Evaluate selected vehicle variant/model-year against actual charger model/revision and verification. Outcomes are compatible, incompatible, or unknown; only verified compatible results are bookable. Version rules and flag affected listings after safety-relevant catalogue changes. Nearby search uses spatial indexes, radius filters, pagination, freshness and privacy-safe location. Label straight-line and routed distance separately.

## API outline
Versioned REST base `/api/v1`, stable errors, pagination and OpenAPI.
Implemented public catalogue reads are paginated at `/catalogue/vehicle-manufacturers`, `/catalogue/vehicle-models`, `/catalogue/vehicle-variants`, `/catalogue/vehicle-model-years`, `/catalogue/charger-manufacturers`, `/catalogue/charger-models`, `/catalogue/connectors`, and `/catalogue/charging-standards`; vehicle-year and charger-model specification resources are also available. `/compatibility?vehicleModelYearId=…&chargerModelId=…` returns an evidence-backed decision. Unknown, unverified, or conflicting evidence is never bookable. These reads currently have no authoritative catalogue seed data.

Development authentication (only when the `dev` or `test` profile and `chargeshare.auth.development-otp-enabled=true` are active) uses `POST /auth/otp/challenges` and `POST /auth/otp/sessions`; the response exposes a development-only code. Sessions use a 15-minute HS256 JWT plus a one-time rotating 30-day refresh token; refresh values are stored as hashes, and reuse revokes the session family. Protected routes authorize from server-side user and role records. Profile and garage APIs include `GET/PUT /me`, catalogue and manual vehicle entry, current/all-session revocation, and account deletion. Production OTP delivery is available through the Twilio Verify adapter when configured; no credentials are bundled, and it remains unavailable until deployment secrets and provider setup are supplied. Phone possession is not identity verification.

Owners can create and edit listings, manage future availability, and pause or activate a reviewed listing. Any listing edit pauses the listing and returns it to staff review; edits are blocked while live bookings depend on the listing. Public listing details expose only approximate coordinates and catalogue connector/specification records. Nearby discovery uses PostGIS radius filtering and supports bounded offset pagination, distance/price/rating/availability sorting, max/min price and charger-model filters, and session-duration matching before totals are calculated.

Booking creation locks the charger listing row for the duration of the transaction, serializing overlapping reservations; PostgreSQL also enforces per-driver idempotency and per-booking review uniqueness. State changes lock the booking row and append audit events. Charging may start only during the reserved interval after both participants confirm arrival, and completion requires both participants. Driver cancellation is supported while owner response or payment is pending. Requirements defer cancellation/refund policy after payment, so confirmed bookings cannot yet be cancelled through a self-service route.

Payment attempts are driver-scoped, idempotent and status-readable; only a verified capture event confirms the booking. Mock callbacks use canonical HMAC-SHA256, while payment event IDs are durably deduplicated and changed-payload replays are rejected. Payment-state notifications are inserted in the same transaction into a user-scoped inbox; push/email/SMS delivery is not configured. An opt-in Razorpay Test Mode client creates paise-denominated orders and verifies checkout/raw webhook HMACs, but the checkout API remains wired only to the no-money mock. Refund request persistence exists without eligibility or processing APIs because the product policy is deferred.

## API readiness

OpenAPI JSON and Swagger UI are generated in the `dev` and `test` profiles at `/v3/api-docs` and `/swagger-ui.html`; both are disabled and protected in `production`. Request DTO and parameter constraints are enforced at the API boundary. Error responses use a stable JSON body with status, safe detail, path, generated request ID, and field errors where applicable. Structured Logstash JSON request logs include method, path (without query values), response status, duration, and request ID. CORS uses exact configured origins and allows the idempotency and mock-signature headers needed by browser clients.

The process applies fixed-window per-source-IP limits (120 API requests/minute by default; OTP challenge start 5/minute and OTP verification 10/minute). This is a per-process guard; multi-instance deployments must apply equivalent or stronger quotas at a trusted ingress or shared rate-limit service, which must strip untrusted forwarded-address headers. Actuator readiness includes database health; `/livez` and `/readyz` are available on the application port. Details remain hidden.
| Area | Resources |
|---|---|
| Identity | `/auth/otp/challenges`, `/auth/otp/sessions`, `/auth/refresh`, `/me`, `/me/sessions/revoke-current`, `/me/sessions/revoke-all`, `/me/vehicles` |
| Catalogue/garage | `/catalogue/*`, `/compatibility`, `/me/vehicles` |
| Listing/search | `/listings`, `/listings/{id}/availability`, `/chargers/nearby`, `/stations/nearby` |
| Booking/session | `/bookings`, `/bookings/{id}`, `/bookings/{id}/session` |
| Payments/notifications | `/me/bookings/{id}/payments`, `/me/payments/{id}`, `/payments/webhooks/mock`, `/me/notifications` |
| Marketplace/support | `/owner/earnings`, `/owner/payout-status`, `/support/tickets`, `/disputes` |
| Admin | `/admin/catalogue`, `/admin/verifications`, `/admin/audit-events` |

Every protected action resolves identity/roles/ownership server-side. Do not expose persistence entities directly.

## Operations and decisions
Local PostGIS/Redis use Compose. Production needs managed database, TLS, secrets, backups, monitoring, logs, alerts and restore drills. Vendor and performance targets are undecided; define SLOs before load testing. A modular monolith limits pilot complexity; PostgreSQL protects booking correctness; provenance supports safe compatibility; provider adapters avoid assumptions; list fallback survives missing map access.

