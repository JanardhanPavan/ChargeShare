# Data model

Separate shared catalogue facts, user-owned physical assets, reservations and financial records. Listings reference catalogue versions rather than copying specifications.

```mermaid
erDiagram
 USER ||--o{ USER_ROLE : has
 USER ||--o{ USER_VEHICLE : registers
 VEHICLE_VARIANT ||--o{ USER_VEHICLE : selected_as
 VEHICLE_MODEL ||--o{ VEHICLE_VARIANT : contains
 VEHICLE_VARIANT ||--o{ VEHICLE_SPECIFICATION : specified_by
 CHARGER_MODEL ||--o{ CHARGER_SPECIFICATION : specified_by
 USER ||--o{ CHARGER_LISTING : owns
 CHARGER_MODEL ||--o{ CHARGER_LISTING : references
 CHARGER_LISTING ||--o{ CHARGER_VERIFICATION : reviewed
 CHARGER_LISTING ||--o{ AVAILABILITY_WINDOW : offers
 USER ||--o{ BOOKING : books
 CHARGER_LISTING ||--o{ BOOKING : reserved
 BOOKING ||--o{ BOOKING_EVENT : records
 BOOKING ||--o| CHARGING_SESSION : has
 BOOKING ||--o{ PAYMENT : paid_by
 PAYMENT ||--o{ REFUND : may_refund
 PAYMENT ||--o{ SETTLEMENT : settles
 USER ||--o{ REVIEW : writes
 USER ||--o{ AUDIT_EVENT : acts
```

## Entities
- Identity: `app_users`, `user_roles`, short-lived `otp_challenges`, hashed JWT `user_sessions`, rotating hashed `user_refresh_tokens`, and `consents`; one user may be driver and owner. Development codes are bcrypt-hashed, short-lived, one-use, and attempt-limited. The development-only code does not set `phone_verified_at` because it does not prove phone possession. Access JWTs expire after 15 minutes and are checked against the current session hash/revocation record; 30-day refresh values are high entropy, one-use, and stored only as SHA-256 hashes. Reuse of a consumed refresh token revokes that session family. Admin grants are restricted/audited.
- Vehicle catalogue: manufacturers, models, variants, model years, specifications with value/unit, source, verification, applicability, review time and revision.
- Charger catalogue: manufacturers, models, hardware revisions/specifications, connectors and standards.
- Compatibility rules: applicability, tri-state outcome, verification, provenance, revision, effective dates, reviewer. Conflicts resolve to UNKNOWN.
- `user_vehicles` are private garage records. Catalogue entries reference a model-year; manual entries store the user's company, model, vehicle category and charging details as `UNVERIFIED`. Manual specifications are not compatibility evidence and cannot be used to book until reviewed catalogue compatibility exists.
- Charger listings reference owner and catalogue revision, separately store physical-equipment claims, protected coordinates and public approximate geometry. Verification evidence is restricted.
- Availability and blackout windows use UTC intervals plus owner timezone for entry.
- Bookings store driver, listing, selected vehicle, interval, price snapshot, currency, idempotency key, expiry and state. Events capture actor/reason/time.
- Sessions store start/end confirmations and reported metrics with provenance; unmetered energy stays unknown.
- Payments/refunds/settlements/fee revisions use decimal-safe amounts, currency, provider references, state, idempotency and reconciliation metadata. Never store raw credentials.
- Notifications, reviews, tickets, disputes and append-only audit events.

## Integrity
Use foreign keys, unique canonical catalogue keys/provider event IDs, nonnegative money checks, valid intervals, explicit currency and unique idempotency scopes. Use a PostgreSQL exclusion constraint for active listing/time overlaps; GiST index PostGIS geography; B-tree indexes status, owner and reservation time. Version catalogue corrections and suspend affected listings for review.

