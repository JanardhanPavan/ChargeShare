# Local live demo

The local demo uses the real Spring API, PostgreSQL 16 with PostGIS, Flyway migrations, and Expo Web. It is development-only: OTP is returned to the UI and payment simulation moves no money. A sourced catalogue seed is available, but no physical charger/listing has been verified or made bookable.

## Open the running demo

- Current Web app: [http://localhost:8093](http://localhost:8093)
- Current backend health: [http://localhost:8182/api/v1/health](http://localhost:8182/api/v1/health)
- Earlier demo processes may also remain available at Web 8092/API 8181.
- PostgreSQL/PostGIS: localhost port 15432 (port 5432 is occupied by the host PostgreSQL service)

The current Windows workstation has other processes using common development ports. The latest build therefore runs Expo Web on 8093 and the API on 8182. The API CORS policy is restricted to the local Web origins.

Useful UI routes: `/` discovery, `/account` onboarding and garage, `/settings` appearance preferences, `/bookings` driver history, `/owner` charger and booking management, `/support` support cases, and `/admin` staff listing review. The support route asks signed-out users to go to the account screen; the admin route explains that an administrator account is required. Staff actions remain protected by backend authorization.

Use the synthetic demo phone `+919000000011` on the account screen. The development OTP appears in the UI; it is not sent by SMS. This account can add the sourced 2024 JSW MG Motor India Comet EV Executive. A prior demo listing, if present in the local database, is fictional, `PENDING_REVIEW / PAUSED`, and has no compatibility claim. It cannot be discovered as a verified bookable match.

## Demo walkthrough

1. Open the Web app and start on **Explore**. The landing screen explains the owner approval and payment steps and marks the map as schematic. Signed-out visitors are asked to choose a vehicle before searching.
2. Open **Account** and use the synthetic number above. The OTP appears in the local UI, then the profile and garage load from the API. Add the seeded 2024 Comet EV Executive if it is not already in the garage.
3. Open **Host** to see the owner journey. A signed-in owner can describe an unlisted charger manually and submit it for review. The API keeps a new listing paused and hides its exact address from discovery; the current demo has no authenticated staff account to complete the review.
4. **Explore** can now assess the seeded Comet EV against the Statiq 3.3 kW Type 2 AC charger. Search results remain empty because catalogue compatibility does not prove that anyone owns or has safely installed that physical charger. **Bookings** therefore has no safe booking or payment-simulation path to demonstrate end to end.
5. **Support** shows the signed-out entry state or the signed-in ticket form. **Staff review** remains protected behind administrator authorization; an ordinary demo user is not promoted to staff.

The backend is the actual Spring API backed by PostgreSQL/PostGIS, not a UI mock. Flyway V14 seeds source-backed catalogue records and compatibility; the live compatibility response is `VERIFIED_MATCH`, `COMPATIBLE`, and includes the MG brochure, Statiq product specifications, and IEC standard references. API health returns `UP`. The browser discovery was checked with the Comet selected around Hyderabad and returned zero scheduled chargers because no verified, available physical charger listing exists. Catalogue compatibility does not verify a specific charger's condition, installation, property permission, or electrical safety. OTP and payment integrations are development-only; the payment simulator moves no money.

## Start after a reboot

From the repository root in PowerShell:

```powershell
$env:POSTGRES_PORT='15432'
docker compose up -d postgres
```

In another PowerShell window, start the API:

```powershell
cd D:\ChargeShare\services\backend
$env:DATABASE_URL='jdbc:postgresql://127.0.0.1:15432/chargeshare'
$env:DATABASE_USERNAME='chargeshare_dev'
$env:DATABASE_PASSWORD='local_only_change_me'
$env:SERVER_PORT='8182'
$env:CHARGESHARE_CORS_ALLOWED_ORIGINS='http://localhost:8093,http://127.0.0.1:8093'
$env:CHARGESHARE_DEVELOPMENT_OTP_ENABLED='true'
$env:CHARGESHARE_MOCK_PAYMENTS_ENABLED='true'
$env:CHARGESHARE_MOCK_PAYMENT_WEBHOOK_SECRET='local-demo-only-no-real-payments-0123456789'
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

The `dev` profile uses Tomcat NIO2 for Windows compatibility. In a third window, start Expo Web:

```powershell
cd D:\ChargeShare\apps\mobile
$env:EXPO_PUBLIC_API_PORT='8182'
$env:EXPO_PUBLIC_MOCK_PAYMENTS='true'
npm run web -- --port 8093
```

To stop, press `Ctrl+C` in each server window. `docker compose down` stops the database container while preserving its named local demo volume.

## Verified during setup

- Flyway applied and validated migrations V1–V14 against PostgreSQL 16.4 with PostGIS.
- `GET /api/v1/health` returned HTTP 200.
- Development OTP created a session; authenticated `GET /api/v1/me` returned the profile and DRIVER role.
- Authenticated listing submission returned `PENDING_REVIEW / PAUSED`; the same account read the listing back.
- Expo Web returned HTTP 200 and the discovery screen was displayed in the browser.
- Expo Web screens were reviewed at desktop and 390 × 844 responsive viewport sizes; the current home screen was restored as the live demo landing page. The support and admin signed-out gates, booking empty state, and owner sign-in state were inspected.
- On 2026-11-09, the API health endpoint returned HTTP 200 on port 8180; the local UI and API both started successfully against the healthy PostGIS 16.4 container, and a browser-origin CORS preflight plus read-only charger catalogue request succeeded.
- Reopened the running Expo Web app and reviewed discovery, account, settings, bookings, owner, support, and admin routes. Signed-out states and the staff access gate rendered; authenticated staff queue and booking flows still need an account walkthrough.
- Expo Web appearance settings were visually reviewed in system, light, and dark modes; dark discovery/map styling was checked. Browser local preference persistence depends on platform storage availability; native persistence remains to be checked on device.
- Full backend suite: 47 tests, zero failures/errors. Mobile ESLint and TypeScript checks pass.

- On 2026-11-09, restarted the local PostGIS 16.4 container and launched Spring API on port 8181 plus Expo Web on port 8092 after the previously documented ports became unavailable. Flyway validated all 13 migrations, the API connected to PostgreSQL and reported `{"status":"UP","application":"ChargeShare"}`, and the browser rendered the signed-out discovery route. The owner, account, booking, and staff flows remain subject to the limitations above.
- On 2026-11-15, restarted the API and Expo Web after Docker Desktop restarted. Docker's port mapping required PostgreSQL host port 15432 because port 5432 is occupied. The API health endpoint and Expo home page both returned HTTP 200. The PostgreSQL booking/payment/session/review integration tests use the separate `chargeshare_test` database, not the demo database.
- On 2026-11-15, launched the V14 build at Web 8093/API 8182. The API applied V14 to the demo database; the seeded Comet EV Executive (2024)/Statiq 3.3 kW charger compatibility endpoint returned a verified compatible result with three evidence references. The signed-in discovery walkthrough showed the Comet in the garage but correctly returned no chargers for the chosen 5 km/time search. The search used generic Hyderabad coordinates, not device location.

This local demo does not provide authoritative catalogue records, physical/electrical inspection evidence, real SMS, real payment processing, or a bookable compatible charger. Those remain explicit product and production blockers.

The browser viewport check is responsive Web evidence, not an Android/iOS device build. No authenticated administrator account is provisioned in the demo, so the staff review queue is shown in its access-gated state. The current demo database and server processes may stop when the development environment is shut down; use the start instructions above to bring them back.
