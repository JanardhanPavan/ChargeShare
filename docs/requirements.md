# Product requirements and scope

ChargeShare connects EV drivers to compatible private chargers and public charging alternatives. Owners register their actual equipment, set availability/pricing, handle bookings, and track earnings. One account can be driver and owner. Administrators manage catalogue quality, safety review, disputes, and policy. Initial market assumption: Hyderabad, Telangana; product name remains configurable.

## MVP
Demonstrate phone OTP sign-in (local development code in `dev`/`test`; provider-delivered SMS in configured production), catalogue vehicle registration plus a clearly unverified manual vehicle-details path, owner registration and confirmation of a physical charger, verified-compatible discovery, availability and transparent pricing, reservation without overlap, idempotent mock/sandbox payment with trusted verification, owner booking view, directions and booking history, completion/cancellation, and auditable financial records.

## Priorities
- **P0:** account lifecycle; provenance-aware vehicle/charger catalogue; garage; physical charger verification; listings/availability/pricing; radius discovery; booking state machine and overlap protection; idempotent mock/sandbox payment; session confirmations, history, reviews, support; tests for authorization, compatibility, pricing, transitions, idempotency, conflicts.
- **P1:** configure and verify production OTP provider credentials, Windows Hello/passkey sign-in, native device testing of optional biometrics, mapping/routing, payment marketplace onboarding, push, admin review/dispute/refund/payout flows, offline freshness, observability and recovery.
- **Later if validated:** charger telemetry/control, energy billing, route planning, advanced clustering, queues, distributed services.

## Non-negotiable rules
- Compatibility is a server-side booking constraint. Unknown/unverified is not compatible.
- Catalogue facts retain source, applicability, review status, and revision. Never invent specifications.
- Distinguish catalogued equipment from the owner''s physical charger and its verification.
- Hide exact private location until an authorized confirmed-booking stage.
- Show availability source and last confirmation; do not imply real time without reliable data.
- No remote control, measured energy, or exact battery-percentage promises without validated integration.
- Use decimal-safe money and currency; provider secrets stay server-side.
- Clearly label development OTP and mock payment; development codes do not prove phone possession, SMS OTP proves phone control only, and mock payments move no money.

## Defaults and open decisions
| Topic | Default | Revisit |
|---|---|---|
| Vehicle categories | Catalogue-driven 2/4 wheelers; 3 wheelers with verified data | Pilot demand/data |
| Backend | Versioned REST modular monolith | Measured operational pressure |
| OTP | Development mock; optional production Twilio Verify adapter | Provider account, India delivery, cost and abuse controls |
| Payments | Simulated provider first | Marketplace settlement, refunds, legal |
| Maps | Provider adapter and list fallback | Coverage, cost, terms |
| Pricing | Fixed/time first | Pilot and tax review |
| Availability | Owner-confirmed windows with freshness | Validated hardware |
| Admin | Restricted separate surface | Staff roles and operations |

Production blockers include provider onboarding, verified catalogue sources, owner/equipment/property checks, electrical suitability, insurance/liability, settlements/refunds/tax, privacy/consumer legal review, incident processes, and production hosting/recovery.

