# ChargeShare

Peer-to-peer EV charger-sharing marketplace, initially targeting a Hyderabad pilot. The intended stack is Expo React Native, Java/Spring Boot modular monolith, PostgreSQL/PostGIS, and Redis where justified.

Repository: [JanardhanPavan/ChargeShare](https://github.com/JanardhanPavan/ChargeShare) (public).

## Status

Milestone 1 is documented in [docs](docs/). The Expo SDK 58 app connects development sign-in, the vehicle garage, owner listing/availability management, nearby discovery, driver booking requests/history/cancellation and mock checkout, two-party session confirmations, driver reviews, support cases, and owner booking workflows to the API. Device foreground location is optional; manual coordinates are supported. The discovery home now has a map-led schematic preview and shared primary navigation; it does not use live map tiles or represent charger coverage. The Spring Boot 4.1.2 API includes public paginated catalogue reads, evidence-gated compatibility, audited listing review, owner availability, PostGIS radius discovery, session history, reviews, and a restricted support queue. Payment simulation confirms only through a signed callback in dev/test profiles and moves no real money. No real payment provider or authoritative catalogue facts are connected. Local PostGIS and Redis services are defined in `compose.yaml`.

The **current local demo is running** at [http://localhost:8093](http://localhost:8093), with API health at [http://localhost:8182/api/v1/health](http://localhost:8182/api/v1/health). It uses development OTP and mock payments. Setup, the synthetic demo account, tested flows, and limitations are in [docs/live-demo.md](docs/live-demo.md).

The original shared research conversation and its master prompt have been reviewed and distilled in [docs/research-summary.md](docs/research-summary.md). The summary maps product decisions, safety and reliability guardrails, and remaining work to the current roadmap. See the [UI demo walkthrough](docs/UI_DEMO.md) for screen captures, mocked flows, and test commands.

## Prerequisites

Java 21, Node 24/npm 11, Git, Docker and Compose are available. Maven, Android SDK/adb and Gradle were not detected. iOS builds require macOS/Xcode and cannot run on this Windows host.

Copy `.env.example` to `.env`, then run `docker compose up -d`; inspect with `docker compose ps`. Values are local development credentials only. Stop with `docker compose down`.

## Structure

- `apps/mobile`: Expo React Native app (foundation started)
- `apps/admin`: restricted staff console (planned)
- `services/backend`: Spring Boot modular monolith (foundation started)
- `infrastructure`: local and deployment configuration
- `docs`: requirements, architecture, data model, security, roadmap

## Milestones

1. Requirements and architecture — documented.
2. Repository and runnable foundation — in progress; mobile checks pass, all 14 migrations validate on PostgreSQL/PostGIS 16, and the local API/Web demo is running. A non-root API container image and GitHub Actions gates now cover backend, PostgreSQL lifecycle, container build, and mobile/Web checks; remote workflow results await publishing the repository. Android/iOS builds and deployment remain.
3. Development auth, profiles, catalogue, compatibility — verified MG Comet EV Executive (2024)/Statiq Type 2 AC starter data and source-backed compatibility are seeded; broader authoritative catalogue coverage and production OTP remain.
4. Charger registration and discovery — owner listing/review, availability, and mobile discovery are implemented; PostgreSQL availability and PostGIS search were exercised with temporary local fixtures; live map tiles/interactions and evidence capture remain.
5. Booking and concurrency controls — booking/payment/session/review workflows and mobile driver/owner flows pass H2-backed tests; full lifecycle and row-lock behavior still need PostgreSQL-backed verification; financial disputes/refunds remain.
6. Simulated/sandbox payments — mock HMAC callback and mobile simulation in dev/test; real provider onboarding, fees, refunds, and settlement remain.
7. Navigation — confirmed-booking directions, owner schedule timestamp disclosure, and an in-session stale-result booking guard are implemented; map browsing/routing, notifications and persistent offline caching remain.
8. Administration, safety, support, audit — listing review, booking-linked user support, and audited staff APIs; self-service account deletion revokes sessions and redacts personal data while retaining pseudonymized booking/payment audit history. Operational staffing, evidence handling, retention schedule and dispute policy remain.
9. Verification and release readiness.

The connected GitHub integration is available for repository work. No extra plugin or MCP server is needed to build the local MVP, and integrations do not reduce model token use. Provider SDKs should be added after OTP, maps, payments/payouts, and push vendors are selected. See [integration and MCP guidance](docs/integrations.md), the [research summary](docs/research-summary.md), the [roadmap](docs/roadmap.md), and [development log](docs/development-log.md).

Production use requires provider credentials and onboarding, verified catalogue data, owner/electrical checks, operational processes, and legal review.

