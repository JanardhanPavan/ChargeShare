# Product research summary

Source: [EV Charger Marketplace Idea shared conversation](https://chatgpt.com/share/6adc3b2c-bdac-83ee-9a2e-a11fc0181fbe) and the user-provided **MASTER PROMPT — BUILD A PRODUCTION-ORIENTED EV CHARGER-SHARING MARKETPLACE**. The shared conversation and prompt were reviewed on 2026-11-09. This file captures product decisions and requirements; it does not treat the research's illustrative prices or examples as verified market facts.

## Product and launch decisions

- Build **ChargeShare**, a peer-to-peer marketplace where EV drivers find and book a compatible private charger, owners earn for unused charging time, and the platform earns a service fee on eligible completed sessions.
- Target Android and iOS with one cross-platform application. Start with both electric two-wheelers and four-wheelers; add other categories only where verified catalogue data supports them.
- Initial market assumption: India, with a potential Hyderabad pilot. The research's selected direction is a working MVP first, complete architecture and technical planning, and a lean budget that uses free tiers where practical.
- Treat ChargeShare as a charging marketplace, not only a station map. Prioritize compatibility, actual equipment, availability, safety, booking correctness, and trust.

## Core user journeys

**Driver:** mobile sign-in → choose a catalogued vehicle → search compatible options by radius or route → compare availability, price, distance and evidence → request a time slot → pay through an explicitly real or simulated provider flow → navigate → jointly confirm the charging session → review and view history.

**Owner:** identify vehicle/charger with as little manual technical entry as possible → load verified catalogue facts → confirm the physical unit or submit it for review → set price and availability → handle a booking → confirm the session → view earnings and payout status.

**Staff:** review listings and evidence, handle reports/support/disputes, and make restricted, reasoned, audited decisions. A completed owner form is not an electrical inspection or legal approval.

## Product guardrails from the research

- Catalogue specifications must be sourced, model-year/variant applicable, versioned, and marked verified or unknown. Do not assume chargers are identical across variants or years; unknown compatibility must not become bookable.
- Never promise a target battery percentage without reliable battery-state data and supported charging control. Use clear fixed/time pricing first; disclose the complete owner, platform, tax, and other fee breakdown before payment.
- Show approximate private locations to browsers; reveal exact addresses only at an authorized booking stage. Distinguish straight-line distance from route distance and owner-confirmed schedules from live telemetry.
- Never present development OTP or mock payments as production services. Do not collect bank passwords, UPI PINs, or raw card security codes; keep provider secrets server-side.
- Treat concurrency, payment callbacks, retries, poor connectivity, stale availability, and recovery as correctness requirements. Confirm bookings only from trusted server/provider state; make retryable operations idempotent.
- Do not claim unlimited scale. Define measurable load targets, test the critical flows, and report actual results. Start with a modular monolith and add costly infrastructure only when justified.
- Validate Indian payment, privacy, consumer, electricity-sharing, tax, property, insurance, and electrical-safety requirements with qualified operators/advisers before production.

## Feature scope and current trace

| Research requirement | Current project evidence | Remaining work |
|---|---|---|
| Cross-platform app, map-led discovery, account/garage, driver booking, owner portal, support and staff review | Expo React Native screens, API integration, shared navigation, system/light/dark appearance settings, catalogue-aware owner listing, List/Map result switching with approximate schematic pins, browser-responsive UI reviewed at 390 × 844, and an owner earnings/payout disclosure for the simulated demo; see [roadmap](roadmap.md) and [development log](development-log.md). | Android/iOS device builds and native interaction/accessibility review; live map tiles, populated marker interaction with valid catalogue data, authenticated staff queue, and real earnings/fee/payout status after provider and policy setup remain. |
| Central vehicle/charger catalogue and automatic configuration | Catalogue schema/API and evidence-gated compatibility exist; V14 seeds a source-backed 2024 MG Comet EV Executive / Statiq Type 2 AC example with all evidence sources returned by the API. | Broader authoritative catalogue coverage; owner self-service catalogue-driven charger registration and label/QR evidence capture. |
| Private charger listing, safe review, schedule, discovery | Owner submission, staff review, availability, PostGIS radius search, approximate location and owner schedule freshness are implemented. | Physical/electrical/property evidence, public-station provider, route-aware matching, and operational review process. |
| Reservation lifecycle and poor-network behavior | Expiring requests, overlap protection, idempotency, signed mock payment, two-party session confirmations, booking history, directions handoff and stale-result guard exist. Five PostgreSQL 16.4 integration checks pass for concurrency, expiry, payment callbacks, session completion, reviews, idempotency, and rebooking. | Persisted offline booking details, robust notification delivery, cancellations/refunds/disputes. |
| Marketplace pricing, payment and payouts | Development-only signed mock payment callback and transparent booking estimate. | Provider onboarding, server-side ledger/reconciliation, platform fee policy, payout onboarding/settlement, tax treatment, refund/dispute operations. |
| High traffic, security, operations and release readiness | Backend authorization/audit, migrations, API tests, local PostGIS demo, privacy safeguards and security/operations docs exist. | Measured load/security/dependency reports, production hosting/observability/backup drills, Android/iOS builds, finalized legal/retention/incident processes. |

## Execution order

The Web/shared UI milestone is complete for the current MVP and has a live walkthrough; native device builds and accessibility review remain environment-dependent. Backend work is now underway: PostgreSQL booking/payment/session/review lifecycle checks pass, and the next readiness work is broader verified data, operations, security/performance evidence, and real provider integrations. The research's example rates and platform percentage are illustrations only and are not configured as commercial policy.

## Verified starter catalogue (2026-11-15)

Flyway V14 adds a deliberately small, source-backed AC compatibility example. The [JSW MG Motor India Comet EV 2024 brochure](https://dealers.mgmotor.co.in/files/banner_images/349472/7446_1734166394_Comet.pdf) identifies the Executive trim, 17.3 kWh battery, Type 2 connection, and 3.3 kW charging; its 7.4 kW AC fast charging statement is limited to FC variants. The [Statiq 3.3 kW Portable EV Charger product page](https://www.statiq.in/3.3kw) specifies a 3.3 kW AC portable charger with Type 2 output. [IEC 62196-2:2025](https://webstore.iec.ch/en/publication/86317) provides the AC connector/inlet dimensional compatibility standard reference.

The seeded Comet EV / Statiq rule is verified as a catalogue match and returns all three evidence sources from the API. This does not mean a real user has that charger or that any individual installation/property is safe, permitted, available, or bookable. The current live discovery therefore correctly shows no charger results until a physical listing completes review and has availability.

