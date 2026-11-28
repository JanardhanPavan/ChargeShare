# ChargeShare UI demo

## Run

Start the local PostgreSQL/PostGIS database, Spring API, and Expo Web app using the PowerShell instructions in [live-demo.md](live-demo.md). The Web app opens at [http://localhost:8093](http://localhost:8093); API health is at [http://localhost:8182/api/v1/health](http://localhost:8182/api/v1/health).

For a clean frontend dependency install, run `npm ci` in `apps/mobile`. Run `npm run web -- --port 8093 --clear` to clear stale Metro bundles before the first browser walkthrough. Frontend checks are `npm run lint`, `npx tsc --noEmit`, `npm test`, and `npm run test:e2e` from `apps/mobile`.

## Screen walkthrough

### Explore

The responsive landing screen explains the owner approval and payment sequence, shows an approximate schematic map, and asks signed-out visitors to sign in before searching. The current local catalogue has no verified, available physical charger, so discovery correctly shows no bookable results.

![ChargeShare discovery on desktop](screens/discovery-desktop.png)

![ChargeShare discovery on a 390 by 844 mobile viewport](screens/discovery-mobile.png)

### Account and garage

Sign in with the synthetic demo number documented in [live-demo.md](live-demo.md). The local development OTP is displayed in the UI and is not sent by SMS or proof of real-world identity. A driver can add the sourced Comet EV Executive from the local catalogue and review profile details.

![Driver garage after adding the sourced vehicle on desktop](screens/driver-garage-desktop.png)

![Driver garage after adding the sourced vehicle on mobile](screens/driver-garage-mobile.png)

If a vehicle is missing from the catalogue, drivers can enter its company, model, 2/3/4-wheeler category, connector type, AC/DC charging rates, and notes. These private garage details are stored as unverified and are excluded from compatibility search and booking until reviewed catalogue data exists.

![Manual vehicle and charging details form on desktop](screens/manual-vehicle-entry-desktop.png)

![Manual vehicle and charging details form on mobile](screens/manual-vehicle-entry-mobile.png)

The desktop and mobile Playwright journey signs in, updates a profile through the API, adds the 2024 Comet EV Executive, and searches the local catalogue. The current database has no verified, scheduled physical charger, so the expected discovery state is empty rather than a fabricated booking.

![Driver availability search with no verified scheduled chargers on desktop](screens/driver-discovery-empty-desktop.png)

![Driver availability search with no verified scheduled chargers on mobile](screens/driver-discovery-empty-mobile.png)

### Host

An owner can submit a physical charger description and availability for review. New submissions remain paused pending staff review; catalogue compatibility alone does not prove ownership, installation quality, property permission, or electrical safety.

The host E2E journey opens the owner portal and checks listing validation. It fills clearly synthetic test data but deliberately leaves physical-charger and safety confirmations unchecked; the UI shows its validation message and sends no listing request. No fake charger is created.

![Host listing form validation and empty dashboard on desktop](screens/host-listing-validation-desktop.png)

![Host listing form validation and empty dashboard on mobile](screens/host-listing-validation-mobile.png)

### Bookings, support, and staff review

The Playwright suite verifies the signed-out booking empty state and host booking-request empty state on desktop and mobile. It does not fabricate a physical listing or payment. A bookable request, owner decision, charging session, and review require a real physical charger listing to be verified and scheduled. Support tickets use the API; staff review requires an authorized staff account and is not available to the synthetic driver.

## What is simulated or unavailable

- Local development OTP is not sent by SMS or proof of phone possession. Production phone OTP is available through the Twilio Verify adapter only after deployment supplies Twilio Account SID, Auth Token, and Verify Service SID; no live credentials are in this repository.
- Face ID/Touch ID/fingerprint can protect a session token in native iOS/Android secure storage after OTP sign-in. A native build and physical enrolled device are needed to exercise it; device hardware is not available in this Windows session. Windows browser login uses SMS OTP when configured; Windows Hello/passkey registration and server verification are not implemented yet.
- Payments use a development HMAC callback and move no money. Production payments, refunds, and payouts are not connected.
- The map is schematic with approximate markers; it has no live tiles, routing, or live charger telemetry.
- Catalogue compatibility is seeded from documented sources. No physical charger listing is currently verified and bookable.
- API and database run locally; the app is not a hosted service.

## Current frontend evidence

Playwright Test is configured for desktop Chromium at 1440 × 900 and mobile Chromium at 390 × 844. All 8 desktop/mobile tests pass: signed-out routes, driver profile/catalogue/search, host validation, and manual vehicle detail entry with the unverified vehicle excluded from discovery. Eight visual snapshots cover Explore, Bookings, Host, and Account at both viewport sizes. Browser page-error and console warning/error checks pass; signed-out route screenshots also assert no horizontal overflow. Lighthouse 13.6.0 on the optimized static production preview scores 91/93/100/100 on mobile and 100/93/100/100 on desktop (Performance/Accessibility/Best Practices/SEO). Journey screenshots are saved under [`docs/screens/`](screens/); booking still needs a verified physical charger.
