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

### Host

An owner can submit a physical charger description and availability for review. New submissions remain paused pending staff review; catalogue compatibility alone does not prove ownership, installation quality, property permission, or electrical safety.

### Bookings, support, and staff review

The intended flows explain request, owner approval, and payment-confirmation stages. A local booking/payment flow cannot be demonstrated safely until a physical charger listing is verified and available. Support tickets use the API; staff review requires an authorized staff account and is not available to the synthetic driver. At the time of this capture, direct navigation to `/bookings` on the main Expo dev server at port 8093 returns `unknown module "59"`; the Playwright run remains blocked while this warm-cache/server issue is resolved.

## What is simulated or unavailable

- OTP is development-only; there is no SMS delivery or identity verification.
- Payments use a development HMAC callback and move no money. Production payments, refunds, and payouts are not connected.
- The map is schematic with approximate markers; it has no live tiles, routing, or live charger telemetry.
- Catalogue compatibility is seeded from documented sources. No physical charger listing is currently verified and bookable.
- API and database run locally; the app is not a hosted service.

## Current frontend evidence

Playwright Test is configured for desktop and mobile Chromium. The complete route/auth suite remains blocked before assertions during local route warm-up; see [PROGRESS.md](../PROGRESS.md). Lighthouse 13.6.0 on the optimized static production preview scores 91/93/100/100 on mobile and 100/93/100/100 on desktop (Performance/Accessibility/Best Practices/SEO). These scores meet the 90-point target. The current screenshots cover the Explore screen on desktop and a 390-by-844 mobile viewport.
