# ChargeShare API

Java 21 / Spring Boot 4.1.2 REST API. Run from this directory:

```powershell
./mvnw.cmd test
./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

The API uses environment-based PostgreSQL settings. Local defaults match the repository Compose file. Public routes include `GET /api/v1/health`, catalogue reads, compatibility assessment, and time/radius-filtered nearby charger search at `GET /api/v1/discovery/chargers`. Discovery returns coarse coordinates, schedule availability, compatibility evidence, aggregate driver ratings, and owner-review request eligibility for verified matches. `/api/v1/me/**` requires a valid bearer session. Drivers can create and manage requests under `/api/v1/me/bookings`; owners can review requests under `/api/v1/me/owner-bookings`. Completed bookings support two-party arrival/start/completion confirmations and a one-time driver review. Support cases are available at `/api/v1/me/support-tickets`; the opener can read/reply to their cases, while `/api/v1/admin/support-tickets/**` is limited to server-loaded `SUPPORT` or `ADMIN` roles and records status changes in an append-only event log. The development payment simulator is available only in `dev` or `test` profiles when `chargeshare.payments.mock.enabled=true`. It accepts HMAC-signed callback events, marks a booking confirmed after a valid simulated capture, and never moves real money. The simulator is excluded from the `production` profile. `POST /api/v1/payments/webhooks/mock` is public by design and rejects requests without a valid `X-Payment-Signature`. Listing review routes under `/api/v1/admin/**` require the server-loaded `ADMIN` role. Development OTP endpoints are available only with the `dev` or `test` Spring profile and `chargeshare.auth.development-otp-enabled=true`; they return the test code in the response. This is not SMS delivery or identity verification and must never be enabled in a deployed environment.

For local development, start Postgres/PostGIS with `docker compose up -d postgres` from the repository root, then run the API from this directory with `$env:SPRING_PROFILES_ACTIVE='dev'; $env:CHARGESHARE_DEVELOPMENT_OTP_ENABLED='true'; .\mvnw.cmd spring-boot:run`. Flyway applies catalogue, identity, booking, payment, review, and support migrations on startup. Browser clients are limited by `CHARGESHARE_CORS_ALLOWED_ORIGINS` (comma-separated exact origins); native clients do not use CORS. Sign in through `POST /api/v1/auth/otp/challenges`, verify the returned development code at `POST /api/v1/auth/otp/sessions`, and use the returned bearer token for `/api/v1/me` and `/api/v1/me/vehicles`. After owner approval, the driver can use the booking screen's clearly labelled mock checkout to exercise the signed callback and confirmed-booking flow; the simulation does not charge money.

The default profile has no local database or CORS fallbacks. Start local development with the `dev` profile. The `production` profile requires `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `CHARGESHARE_CORS_ALLOWED_ORIGINS`, and a random `CHARGESHARE_JWT_SECRET` of at least 32 UTF-8 bytes; it disables development OTP and mock payments. Access JWTs expire in 15 minutes. `POST /api/v1/auth/refresh` rotates the 30-day refresh token; clients must replace both tokens on every successful refresh. Reusing a prior refresh token revokes that session. To enable real phone OTP, set `CHARGESHARE_AUTH_SMS_PROVIDER=twilio` and inject `CHARGESHARE_TWILIO_ACCOUNT_SID`, `CHARGESHARE_TWILIO_AUTH_TOKEN`, and `CHARGESHARE_TWILIO_VERIFY_SERVICE_SID` from your deployment secret store. The Twilio Verify adapter sends and checks codes; no credentials are bundled in this repository. Until those values are configured, production OTP is unavailable. The deployment must also supply a managed database and exact HTTPS browser origins.

In `dev` and `test`, interactive API documentation is at `/swagger-ui.html` and the OpenAPI document is at `/v3/api-docs`. Both are disabled and authenticated in `production`. Validation and authorization errors return a stable JSON structure with a request ID; the response also carries `X-Request-Id`. Console logs use Logstash JSON with method, path (without query parameters), status, duration, and request ID. `/livez` is the liveness probe; `/readyz` and `/actuator/health/readiness` include database readiness. Health detail is not exposed.

Application rate limits default to 120 requests per source IP per minute, 5 OTP challenge starts per minute, and 10 OTP verification attempts per minute. Configure with `CHARGESHARE_RATE_LIMIT_API_PER_MINUTE`, `CHARGESHARE_RATE_LIMIT_OTP_START_PER_MINUTE`, `CHARGESHARE_RATE_LIMIT_OTP_VERIFY_PER_MINUTE`, and `CHARGESHARE_RATE_LIMIT_WINDOW_SECONDS`. These in-memory counters apply per API process; production with multiple replicas must also enforce fleet-wide quotas at a trusted ingress/shared service. The ingress must strip client-supplied forwarding headers before setting trusted source addresses.

Owner charger routes include `GET/POST /api/v1/me/listings`, `GET/PUT /api/v1/me/listings/{id}`, `PUT` pause/activate routes, and availability list/add/remove routes. Listing edits require physical-charger and safety attestations and reset the listing to `PENDING_REVIEW`/`PAUSED`. Public `GET /api/v1/listings/{id}` returns details only for verified, active listings and never returns the exact address. Discovery at `GET /api/v1/discovery/chargers` defaults to 20 items and supports `limit` (1–100), `offset` (0–100000), `sort` (`DISTANCE`, `PRICE`, `RATING`, `AVAILABILITY`), `minimumPricePaise`, `maximumPricePaise`, and `chargerModelId`; `total`/`hasMore` describe matching availability windows. Price values are integer paise.

## Container image

Build the API image from the repository root:

```bash
docker build --file services/backend/Dockerfile --tag chargeshare-api:local services/backend
```

The image runs as UID 10001 on port 8080 and contains only the packaged API and Java runtime. For deployment, set `SPRING_PROFILES_ACTIVE=production` and provide database credentials and exact browser origins through the platform's secret/environment mechanism. Terminate TLS at a trusted ingress or load balancer. Do not bake secrets into the image or container build arguments.

Maven is not installed globally; the Maven Wrapper downloads the declared Maven distribution when first used. The test profile uses in-memory H2 with migrations disabled; it exercises the HTTP/session/garage flow but is not a substitute for applying PostgreSQL/PostGIS migrations.

## PostgreSQL booking integration checks

The default test suite skips `PostgresBookingIntegrationTests`. These checks use PostgreSQL itself for booking locking and lifecycle behavior. Create a disposable database and a dedicated login once; never point them at the live demo database. The separate port avoids conflicts with a locally installed PostgreSQL server. From the repository root:

```powershell
Set-Location D:\ChargeShare
$env:POSTGRES_PORT='15432'
docker compose up -d postgres
docker compose exec postgres psql -U chargeshare_dev -d postgres -c "CREATE ROLE chargeshare_test_runner LOGIN PASSWORD 'chargeshare_test_runner_local_2026';"
docker compose exec postgres psql -U chargeshare_dev -d postgres -c "CREATE DATABASE chargeshare_test OWNER chargeshare_test_runner;"
docker compose exec postgres psql -U chargeshare_dev -d chargeshare_test -c "CREATE EXTENSION IF NOT EXISTS postgis;"
```

Then run the opt-in checks from `services/backend`. Flyway applies all migrations to the test database, and each test removes its fixture rows afterward:

```powershell
Set-Location D:\ChargeShare\services\backend
$env:CHARGESHARE_POSTGRES_TEST_URL='jdbc:postgresql://127.0.0.1:15432/chargeshare_test'
$env:CHARGESHARE_POSTGRES_TEST_USERNAME='chargeshare_test_runner'
$env:CHARGESHARE_POSTGRES_TEST_PASSWORD='chargeshare_test_runner_local_2026'
.\mvnw.cmd '-Dchargeshare.postgres.integration=true' '-Dtest=PostgresBookingIntegrationTests' test
```

The six checks cover overlapping concurrent requests, idempotent replay, owner acceptance, expiry and rebooking, signed payment callback idempotency, two-party session completion, one-time reviews, and the source-backed starter catalogue match. They do not cover real provider settlement, refunds, or disputes.
# Account deletion

`DELETE /api/v1/me/account` requires an authenticated user session. It returns `204` after revoking sessions and redacting profile and listing data. It returns `409` while active bookings, payment reconciliation, or disputes remain; staff accounts must use the future staff offboarding workflow. Historical booking/payment/audit records are retained against a phone-free tombstone account as described in `docs/security-privacy.md`.

# Payments, refunds, and notifications

Local `dev`/`test` checkout stays on the no-money mock provider. Payment attempts are idempotent, driver-only status reads are available at `GET /api/v1/me/payments/{paymentId}`, signed webhook event IDs are deduplicated, and verified payment-state changes create persistent in-app notifications. Read the latest 50 at `GET /api/v1/me/notifications`; mark one read with `POST /api/v1/me/notifications/{id}/read`. These events are not delivered by email, SMS, or push.

A server-only Razorpay Test Mode client is available as a sandbox preparation building block. It stays disabled unless `CHARGESHARE_RAZORPAY_SANDBOX_ENABLED=true` and all three server variables are present: `CHARGESHARE_RAZORPAY_KEY_ID` beginning `rzp_test_`, `CHARGESHARE_RAZORPAY_KEY_SECRET`, and `CHARGESHARE_RAZORPAY_WEBHOOK_SECRET`. Keep secrets in a local/deployment secret store. The client is absent in the production profile, rejects live key IDs, and returns only the non-secret test key ID with an order. It provides test-order creation plus checkout and raw-webhook signature verification, but the checkout API still selects the mock provider; there is no active real payment path. Wire a reviewed provider-specific callback and durable event reconciliation before enabling sandbox checkout. See [Razorpay Create an Order](https://razorpay.com/docs/api/orders/create/) and [Razorpay webhook signature validation](https://razorpay.com/docs/webhooks/validate-test/).

Migration V18 adds an idempotent refund request ledger with constrained workflow states. Refund eligibility, fee rules, and settlement policy are deferred in the requirements, so there is no refund request endpoint or provider execution and this table does not move funds.
