# ChargeShare backend demo

This guide starts a clean local ChargeShare stack and walks through the host-to-driver lifecycle using the real Spring API and PostgreSQL/PostGIS database. It is written for Windows PowerShell; the API requests can also be copied to `curl` with equivalent JSON bodies.

## Prerequisites

- Windows 10/11 with PowerShell and Docker Desktop running with Linux containers and Docker Compose v2.
- Java 21.
- Maven 3.10 or later on `PATH` ([Apache Maven downloads and install guide](https://maven.apache.org/download.cgi)). This repository currently has no Maven Wrapper.
- Node.js 24 and npm 11.
- A browser. Native Android/iOS builds are not needed for the Expo Web walkthrough.

Check the tools before starting:

```powershell
java -version
mvn -version
node --version
npm --version
docker compose version
```

## Environment configuration

The checked-in example credentials are for a single developer machine only. Never reuse them for a shared environment. From the repository root, create the Compose environment file if it does not already exist (preserve any existing local settings):

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

The defaults use PostgreSQL database `chargeshare`, user `chargeshare_dev`, password `local_only_change_me`, and host port `5432`. If that port is occupied, edit `POSTGRES_PORT` in `.env` and use the same port in `DATABASE_URL` below. Redis is defined in Compose but is optional and is not required by the current API demo.

Copy the Expo example environment file if it does not already exist and enable the no-money simulator for this development walkthrough:

```powershell
if (-not (Test-Path apps/mobile/.env.local)) { Copy-Item apps/mobile/.env.example apps/mobile/.env.local }
```

Set `EXPO_PUBLIC_API_PORT=8080` and `EXPO_PUBLIC_MOCK_PAYMENTS=true` in `apps/mobile/.env.local`. If you choose another API port, update both values used by the backend and this Expo setting. The API must allow the browser origin `http://localhost:8081` (and `http://127.0.0.1:8081` if you open the latter).

## Start the database

From the repository root:

```powershell
docker compose up -d postgres
docker compose ps
docker compose logs --tail 50 postgres
```

Wait until the `postgres` service reports `healthy`. PostgreSQL 16 with PostGIS is the only Compose service needed for this walkthrough. Flyway applies the database migrations when the API starts; do not create tables manually.

## Start the backend

Open a new PowerShell window. From the repository root, set the local development environment and start Spring Boot:

```powershell
cd services/backend
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SERVER_PORT = '8080'
$env:DATABASE_URL = 'jdbc:postgresql://127.0.0.1:5432/chargeshare'
$env:DATABASE_USERNAME = 'chargeshare_dev'
$env:DATABASE_PASSWORD = 'local_only_change_me'
$env:CHARGESHARE_DEVELOPMENT_OTP_ENABLED = 'true'
$env:CHARGESHARE_MOCK_PAYMENTS_ENABLED = 'true'
$env:CHARGESHARE_JWT_SECRET = 'local-only-jwt-signing-secret-change-me-32bytes'
$env:CHARGESHARE_CORS_ALLOWED_ORIGINS = 'http://localhost:8081,http://127.0.0.1:8081'
mvn spring-boot:run
```

These values must match `.env`. The `dev` profile enables local OTP and mock payments; the default profile does not. On startup Flyway should validate/apply all migrations, currently through V19. Check the health endpoint:

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/health
```

Expected response: `status` is `UP` and `application` is `ChargeShare`.

## Start the frontend

Open another PowerShell window:

```powershell
cd apps/mobile
npm ci
npm run web -- --port 8081
```

Open [http://localhost:8081](http://localhost:8081). The app uses the Spring API; the explicit Expo development flag enables only the clearly labelled mock payment flow. OTP codes are delivered in the API response and UI, not by SMS.

## API documentation

With the backend running in the `dev` profile:

- Swagger UI: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- OpenAPI JSON: [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- Health: [http://localhost:8080/api/v1/health](http://localhost:8080/api/v1/health)

Swagger UI and OpenAPI are disabled in the production profile.

## Development users and seeded data

A clean database has **no pre-seeded user accounts**. The first successful development OTP verification creates a local account with the `DRIVER` role. Use any valid E.164-format phone number you control for the demo; a phone number in development mode is only an account key and is not verified or sent an SMS. Wait at least 60 seconds before requesting another OTP for the same number.

The migrations seed a small, source-backed catalogue rather than user accounts or public charger listings. It includes a 2024 JSW MG Motor India Comet EV Executive and a Statiq 3.3 kW Portable EV Charger with Type 2 AC / IEC 62196-2 compatibility evidence. Catalogue compatibility does not mean a particular person's charger has been inspected.

Creating a listing grants the signed-in host the `OWNER` role. There is no default administrator account. For a local demo only, create a separate account through OTP, then grant it `ADMIN` from the local Postgres shell after reviewing the security note in the workflow below. Do not run that SQL on a shared or production database.

## Example API requests

The following PowerShell example requests a local OTP challenge, verifies the development code returned by the API, and uses the resulting bearer token. Replace the example phone with a valid E.164 value. The code is local-only and must not be described as SMS verification.

```powershell
$api = 'http://localhost:8080/api/v1'
$challenge = Invoke-RestMethod -Method Post `
  -Uri "$api/auth/otp/challenges" `
  -ContentType 'application/json' `
  -Body (@{ phoneE164 = '+919000000011' } | ConvertTo-Json)

$challenge.developmentCode # shown only by the development API
$session = Invoke-RestMethod -Method Post `
  -Uri "$api/auth/otp/sessions" `
  -ContentType 'application/json' `
  -Body (@{ challengeId = $challenge.challengeId; code = $challenge.developmentCode } | ConvertTo-Json)

$token = $session.accessToken
$headers = @{ Authorization = "Bearer $token" }
Invoke-RestMethod -Uri "$api/me" -Headers $headers
Invoke-RestMethod -Uri "$api/catalogue/charger-manufacturers" # public catalogue read
```

The access token expires after 15 minutes. Use `POST /api/v1/auth/refresh` with the current refresh token to rotate a session; replace both tokens after a successful refresh. Do not put tokens or provider secrets in source code, screenshots, or shared logs.

Example host listing request. Resolve the seeded Statiq model ID from the public catalogue first:

```powershell
$chargerPage = Invoke-RestMethod -Uri "$api/catalogue/charger-models?search=3.3%20kW"
$chargerModelId = ($chargerPage.items | Where-Object { $_.displayName -eq '3.3 kW Portable EV Charger' } | Select-Object -First 1).id
```

Then submit a listing only when the physical equipment and safety statements are true:

```powershell
$listingBody = @{
  title = 'My home charger'
  chargerModelId = $chargerModelId
  manualChargerDescription = $null
  latitude = 17.3850
  longitude = 78.4867
  privateAddress = 'Host actual private address'
  pricePerHourPaise = 1000
  physicalChargerConfirmed = $true
  safetyRequirementsAcknowledged = $true
} | ConvertTo-Json

Invoke-RestMethod -Method Post -Uri "$api/me/listings" `
  -Headers $headers -ContentType 'application/json' -Body $listingBody
```

Only submit those confirmations if they are true for the physical equipment and property. A new listing is private, `PENDING_REVIEW`, and `PAUSED`; it cannot be booked until staff review and host activation.

## Host-to-driver walkthrough

This flow uses the browser UI for normal host and driver actions. Use real physical charger information and approve a listing only after a genuine safety/evidence review. If no suitable charger is available, do not create a fake public listing; the automated B8 E2E test uses an isolated disposable test database and cleans up its synthetic fixture.

1. **Create the host.** Open **Account**, request a code for a valid E.164 number, enter the development code shown on the screen, then open **Host**.
2. **Submit a charger.** Select a catalogue charger if it matches the equipment, or enter the label details for staff review. Set the real location and private address, an hourly price, and truthful safety confirmations. Submit. The API returns a `PENDING_REVIEW` / `PAUSED` listing.
3. **Create a local reviewer account.** Sign in with a different E.164 number in the local app. In a PowerShell terminal at the repository root, grant that already-created user the development administrator role, replacing the sample number:

   ```powershell
   docker compose exec postgres psql -U chargeshare_dev -d chargeshare -c "INSERT INTO user_roles (user_id, role) SELECT id, 'ADMIN' FROM app_users WHERE phone_e164 = '+919000000013' AND deleted_at IS NULL ON CONFLICT (user_id, role) DO NOTHING;"
   ```

   This SQL is a local development shortcut, not an account provisioning feature. Do not grant roles this way in a shared environment. The application's server loads roles from the database for authorization.

4. **Review the listing.** Open `/admin` in the browser signed in as the reviewer. Review the submitted details and independently collected physical/electrical evidence before approving it; evidence files are not stored in this app. Approval changes verification to `VERIFIED` but keeps the listing `PAUSED`.
5. **Schedule and activate.** Sign back in as the host, open **Host**, add a future availability window, and activate the reviewed listing. Both steps are required for discovery.
6. **Create the driver garage.** Use a third account (or the host account for a shorter demo) and add the seeded 2024 Comet EV Executive from **Account → Add vehicle**. Compatibility checks use verified catalogue records.
7. **Find and request a charger.** Open **Explore**, set the search area near the listing, choose a future time inside its availability window, and search. Open the compatible listing and request it. The driver sees a pending owner decision.
8. **Accept the request.** Sign in as the host, open **Host**, and accept the driver's request in **Booking requests**. This starts a short payment window; it does not yet confirm a paid booking.
9. **Complete mock checkout.** Sign in as the driver, open **Bookings**, and select the clearly labelled development checkout. The signed mock provider callback changes the booking to confirmed. No money is moved.
10. **Verify API state.** With the driver's bearer token, inspect `GET /api/v1/me/bookings` and `GET /api/v1/me/payments/{paymentId}`. The booking should be confirmed and the payment status captured in mock mode. The booking event history is available at `GET /api/v1/me/bookings/{bookingId}/events`.

To run the isolated synthetic host-to-driver flow (which creates and then removes test-only records), use the E2E instructions in [performance-testing.md](performance-testing.md) and supply a disposable PostgreSQL database. Never use the local demo database for the automated fixture if it contains data you want to keep.

## Mock and real integrations

| Area | Local demo behavior | Production status |
| --- | --- | --- |
| Authentication | Development OTP code is returned by the local API; no SMS is sent and no phone ownership is verified. | Twilio Verify requires real account/service credentials; it is not configured here. |
| Payments | The development mock signs a callback, confirms test payment state, and transfers no money. | Real checkout/provider selection, payouts, fees, and settlement are not enabled. Razorpay sandbox preparation is not selected by the app. |
| Maps/location | Manual coordinates and a schematic discovery map; no live map tiles or routing. | Maps provider is not configured. |
| Catalogue/compatibility | A small source-backed catalogue; compatibility is based on its listed connector/evidence. | Broader authoritative catalogue and per-device inspection are outstanding. |
| Notifications | Persistent in-app event records. | No outbound SMS, email, or push delivery is configured. |
| Redis | Available as an optional Compose service. | The current API demo does not depend on Redis. |

## Known limitations

- Development OTP is not real identity verification. Never enable it in a deployed environment.
- A verified catalogue match does not certify ownership, charger condition, installation, permissions, or electrical safety. Human review and evidence are required before a real listing becomes bookable.
- No real payment is taken. No payout, settlement, or refund execution is provided by the demo.
- Real SMS, map tiles, push notifications, and a full authoritative vehicle/charger catalogue need selected providers or operational data.
- Responsive mobile browser testing is available; a physical Android or iOS device build and native biometric acceptance test are separate release checks.
- Use only local sample credentials. For a clean reset of this development database, `docker compose down -v` removes the Compose Postgres/Redis volumes and all local records. This is destructive: confirm the active Compose project and back up anything you need before running it.

## Stop the demo

Press `Ctrl+C` in the Expo and Spring Boot terminals. Stop the database without deleting its volume:

```powershell
docker compose down
```

The database volume remains for the next run. Only use `docker compose down -v` when intentionally discarding all local Compose data.
