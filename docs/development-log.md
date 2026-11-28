# Development log

## 2026-10-24 — inspection and foundation
- `D:\ChargeShare` started empty. Git was initialized.
- Available: Temurin Java 21, Node 24.13/npm 11.10, Git 2.53, Docker 29.5/Compose 5.1. Maven, Android SDK/adb and Gradle were absent; iOS builds require macOS/Xcode.
- The pasted master prompt informed the initial requirements. The share URL first returned a research-connector cache miss; the full shared conversation was later recovered in the browser and summarized in [research-summary.md](research-summary.md) on 2026-11-09.
- `docker compose config --quiet` passes. `docker compose up -d` could not start because the Docker Desktop Linux engine pipe is unavailable.
- Mobile scaffold: Expo SDK 58 / React Native 0.88 / TypeScript. Discovery preview supports text search and 5/10/custom radius. All fixture data is labeled sample-only, and technical compatibility/specs remain unknown. No live map, auth, API, booking, or payment.
- Expo SecureStore installed for upcoming session work. Provider SDKs are deferred until vendors are selected.
- Mobile checks pass: `npm run lint`, `npx tsc --noEmit`, and `npx expo export --platform web`. No Android/iOS native build ran (SDK absent/macOS required).
- npm audit reports five high advisories below Expo CLI dependencies (node-forge and zod). Non-breaking audit fix did not resolve them; forced fix proposes Expo 44.0.6. Kept Expo 58; recheck for upstream-compatible fixes before release.
- Backend scaffold: Java 21 / Spring Boot 4.1.2 / Maven Wrapper, public versioned health endpoint, restricted stateless API defaults, H2 test profile and initial PostGIS/Flyway catalogue schema.
- Backend test: Maven Wrapper reports 1 test passed, 0 failures/errors (health response). An additional unauthenticated status test did not finish reliably in this Windows environment and was removed; protected-route status needs retesting.
- Backend test uses H2 and does not apply the PostGIS migration. Docker being unavailable blocks PostgreSQL migration verification.

## 2026-10-24 — Java 25 target experiment (reverted)
- A Java 25 target was attempted, but this workspace has Temurin Java 21 and the test run did not complete reliably. The change was reverted; the current Maven target and documented prerequisite are Java 21.

## 2026-10-24 — catalogue and compatibility API foundation
- Added paginated public read endpoints for vehicle and charger manufacturers/models, variants, model years, technical specifications, connectors and charging standards. API test confirms public catalogue access and pagination using a test-only manufacturer.
- Added compatibility assessment endpoint. Booking eligibility requires a verified compatible rule, verified vehicle-year and charger catalogue entries, and a verified common connector/standard interface with sources. Unknown/missing/unverified evidence is non-bookable; multiple overlapping active rules are surfaced as unknown. Future rules are excluded until their effective start.
- Added database checks requiring source provenance on verified catalogue and interface relationships.
- Backend Maven test passes: 10 tests, 0 failures/errors. The compatibility query is exercised against a focused H2 schema; PostgreSQL/PostGIS migration execution remains unverified until Docker Postgres is available.
- No real catalogue facts were seeded. Authentication, profile, and garage were later added; listing submission is documented below. Admin review tooling remains upcoming.

## 2026-10-24 — development identity, profile, and garage
- Added a development/test-only OTP API, requiring both a non-production Spring profile and an explicit enable property. OTPs are bcrypt-hashed, expire after five minutes, are consumed once, and allow at most five attempts; challenge requests are cooldown/rate limited. The development code is returned in the API response and explicitly does not prove identity or send SMS.
- Added opaque random bearer sessions stored as SHA-256 hashes, server-side role loading, expiry checks and current-session revocation. Production profile defaults the development OTP property off.
- Added authenticated profile read/update and private garage list/add/remove endpoints. Garage entries reference catalogue model-years and do not duplicate technical facts.
- End-to-end MockMvc flow verifies unauthenticated access rejection, OTP failure/success, five-attempt lockout, one-time code consumption, session/profile access, profile update, garage registration/listing, and logout invalidation. A separate production-profile check confirms the OTP endpoint is not registered even if its enable flag is set. Maven test passes: 13 tests, 0 failures/errors.
- Production SMS OTP, recovery/account deletion and user consent workflows remain unimplemented. PostgreSQL/PostGIS V4 migration execution still awaits a working Docker engine.

## 2026-10-24 — mobile account integration
- Added a cross-platform Account route wired to the development OTP, profile, catalogue picker, garage and logout API. Vehicle addition walks manufacturer → model → variant → year; it does not ask users to type catalogue IDs. The empty catalogue state explains why no choices are available until sourced data is reviewed and loaded.
- Native iOS/Android store bearer sessions with Expo SecureStore. Since SecureStore is native-only, web keeps tokens in memory and clears them on reload rather than using localStorage. Configure `EXPO_PUBLIC_API_URL` for browser, Android emulator, simulator, or device networking.
- Added exact-origin configurable API CORS for the local Expo web origin and a preflight test.
- Mobile checks pass: ESLint, `tsc --noEmit`, and `expo export --platform web` (web export required elevated filesystem access after a sandbox `EPERM`). Backend Maven suite passes: 14 tests, 0 failures/errors.
- Native app execution/build was not run because this Windows host lacks Android SDK/adb and iOS requires macOS/Xcode. The Expo 58 docs identify SecureStore as Android/iOS/tvOS support, which is why web handling is separate.

## 2026-10-24 — owner charger listing submission
- Added V5 listing storage for private exact coordinates/address, approximate coordinates, hourly INR paise pricing, physical-charger confirmation, safety acknowledgement, review state, and owner-controlled status. The PostGIS migration creates a GiST expression index for eventual approximate-location discovery.
- Added authenticated listing create/list/pause endpoints. Unknown physical chargers can be described for manual review. Every new listing is `PENDING_REVIEW` and `PAUSED`; it cannot be activated until verified. Exact address/coordinates are not returned by the owner listing API response; discovery API is not implemented yet.
- Added the mobile owner portal for charger description, private address, location, hourly price, required confirmations, listing status, and pause requests. Vehicle compatibility and availability setup are still absent.
- An owner role is granted transactionally upon successful listing submission, serialized on the account row to avoid duplicate concurrent role grants. Focused backend tests pass: 2 listing controller tests; 7 compatibility policy tests. Mobile ESLint, TypeScript, and Expo web export pass; the export includes the owner route.
- H2 verifies endpoint behavior but does not execute V5 or its PostGIS index. Postgres/PostGIS migration verification remains outstanding while Docker is unavailable.

## 2026-10-24 — audited charger listing review
- Added V6 append-only review events and an administrator-only review queue with approve/reject actions. Review notes are required and record the reviewer, decision, and verification-state transition.
- An approval changes verification to `VERIFIED` but leaves the listing `PAUSED`. Rejected and previously reviewed listings cannot be reviewed again through this endpoint. The queue omits exact address and coordinates; regular users receive 403 from these operations.
- Focused backend tests pass: 11 tests total across listing controller/review flows and compatibility policy. They cover listing submission, duplicate owner-role grant, required physical confirmation, approval/rejection audit, paused approval, repeat-review conflict and role rejection.
- No photo/electrical inspection evidence or production admin provisioning is implemented. Admin decisions must be supported by an operational review process before real listings can be activated. V5/V6 PostGIS/PostgreSQL migration execution remains unverified without Docker/Postgres.

## 2026-10-24 — owner availability and activation gates
- Added V7 availability windows with session-duration constraints. The owner API locks the listing while writing windows, rejects overlap and windows on unverified listings, and allows activation only after admin verification and at least one future window. Approval does not activate a listing; owners can pause it at any time.
- Added the owner app controls for local-time window entry, schedule display and activate/pause. The API stores UTC instants and explains the device time zone in the form.
- Focused backend listing tests pass: 5 tests covering review gates, scheduling, overlap rejection, activation prerequisites, and ownership. Mobile ESLint, TypeScript, and Expo web export pass; the owner availability route bundles.
- Recurring schedules, blackout management, bookings that consume availability, and public discovery search are not implemented. PostgreSQL migration execution remains outstanding.

## 2026-10-24 — nearby charger discovery API
- Added public `GET /api/v1/discovery/chargers`, requiring a vehicle model year, search center, 1–100 km radius, and future interval. It returns only verified, active private listings whose scheduled availability contains the entire requested interval and whose allowed session duration fits the query.
- PostgreSQL uses PostGIS `ST_DWithin` against the coarse-coordinate GiST index and sorts by distance. H2 uses a Haversine fallback for isolated tests. Exact address and coordinates are never selected.
- Results attach the evidence-based compatibility decision. Unidentified, unknown, or incompatible equipment is never requestable. At the time of this entry, booking requests had not yet been implemented.
- Focused backend tests pass: 14 across discovery radius/time/status filtering, vehicle catalogue lookup, unknown compatibility, listing review/availability, and compatibility policy.
- The PostGIS query is not yet exercised on PostgreSQL; mobile discovery/map integration, public charger data, and booking are outstanding.

## 2026-10-24 — mobile nearby search
- Replaced the sample-only discovery cards with a live API search form using a selected vehicle from the garage, optional foreground device location or manual coordinates, 5/10/custom radius, and a future charging time window.
- Added SDK 58 compatible `expo-location` and its foreground-only permission message. Permission is requested on explicit user action; denied access leaves manual coordinate entry available.
- Search results show coarse distance, requested schedule, allowed duration, hourly price, and evidence-based compatibility. At the time of this entry, booking requests were not enabled; unknown matches remain visibly unconfirmed.
- Mobile ESLint, TypeScript, and Expo web export pass; the index route bundles with the new API-driven UI. Native device permission behavior has not been exercised on Android/iOS in this Windows environment.

## 2026-10-24 — booking request lifecycle
- Added V8 bookings and immutable transition-event tables, idempotency keys, request fingerprints, expiry and overlap indexes. Creation locks the listing row before checking active reservations so concurrent drivers cannot reserve an overlapping interval.
- Added authenticated driver booking create/detail/history/cancel/event routes and owner booking decision/history routes. Requests require a verified active charger, evidence-based compatible garage vehicle, and a matching availability window.
- New requests enter `PENDING_OWNER` for ten minutes. Owner acceptance advances to `AWAITING_PAYMENT` for ten minutes. At the time of this entry, provider-verified payment was not implemented, so the booking could not become `CONFIRMED`. Owner rejection and driver cancellation are audited and retry-safe.
- Focused backend suite passes: 21 tests across booking (including two concurrent drivers racing for the same slot), listing, discovery repository, and compatibility policy.
- PostgreSQL migration and row-lock behavior remain unverified because local Docker/PostGIS is unavailable. Payment callbacks, confirmation, arrival/session completion, refunds/disputes, and a financial ledger remain future work.

## 2026-11-09 — mobile booking request workflows
- Connected verified-compatible discovery results to the backend booking request API. The mobile client reuses an idempotency key when retrying the same failed request.
- Added driver request history and cancellation, plus owner request listing and accept/decline actions in the owner portal. UI copy states that owner acceptance opens a payment window but is not a paid confirmation; no payment is collected.
- Updated discovery contract messaging to distinguish compatible request eligibility from payment confirmation. Unknown and incompatible chargers remain non-requestable.
- Mobile lint, TypeScript, Expo web export, and Expo Doctor pass; the export bundles discovery, booking history, account and owner routes, and Doctor reports 20/20 checks. The full backend suite passes: 28 tests across booking, Spring MockMvc integration, compatibility, discovery, listing, and production-profile security. Device builds and full mobile/backend interaction still need exercising.
- Expo Doctor initially found 14 SDK 58 package version mismatches. Ran `npx expo install --fix`; it aligned the packages and added the `expo-image` and `expo-web-browser` config plugins. Expo Doctor now passes all 20 checks. npm reported 13 dependency advisories (12 moderate, 1 high); they need triage before release.

## 2026-11-09 — mock payment and confirmed booking flow
- Added V9 payment attempts and provider-event records, idempotent initiation, HMAC callback verification, amount/currency/reference checks, duplicate-event replay protection, and late/duplicate success states. The mock provider and routes are enabled only in `dev` and `test`, and explicitly excluded from `production`.
- A verified simulated capture advances `AWAITING_PAYMENT` to `CONFIRMED`; the response and app state that no real funds moved. No booking is confirmed on payment initiation. Late captures expire the hold and are flagged for reconciliation instead of confirming.
- Added a mobile mock checkout action for owner-approved requests. Confirmed driver history can now show the exact charger address; pending and unpaid bookings return no exact address.
- Full backend suite passes: 38 tests, including signed callback success, forged signature and amount rejection, replay, late success, payment-window enforcement, production-profile exclusion, and address privacy. Mobile lint, TypeScript, Expo web export, and Expo Doctor (20/20) pass.
- A real gateway, failure/timeout reconciliation, refunds, marketplace fee policy, payouts/settlement, and PostgreSQL execution of V9 remain outstanding. npm reported 13 dependency advisories (12 moderate, 1 high) during dependency installation and they still need triage.

## 2026-11-09 — two-party charging session lifecycle
- Added V10 participant confirmation timestamps and state consistency checks for driver/owner arrival, session start, and completion.
- Either participant can confirm arrival; the booking becomes `ARRIVED` only after both do. Start is blocked until both arrival confirmations exist. Each party confirms completion independently; the booking becomes `COMPLETED` only after both confirm. Repeated confirmations are idempotent and event history records each first confirmation.
- Added participant-authorized session confirmation API and controls to driver booking history and owner portal. Booking responses expose each party's confirmation flags only to booking participants.
- Full backend suite passes: 40 tests, 0 failures/errors, including the new two-party progression, retry, authorization, and out-of-order guard cases. Mobile ESLint and TypeScript pass; Expo web export includes the updated booking and owner screens.
- No energy measurement, charger telemetry, money adjustment, refund/dispute workflow, or provider notification is implied by these manual confirmations. PostgreSQL migration execution remains outstanding.

## 2026-11-09 — completed-booking driver reviews
- Added V11 `booking_reviews` with a one-review-per-booking constraint, 1–5 rating check, bounded optional comment, and listing index.
- Only the driver may review a `COMPLETED` booking. Identical retries return the original response; changing an already submitted rating/comment is rejected. Owner and unrelated accounts cannot review.
- Discovery results now include anonymized average rating and count, and driver booking history provides a post-completion rating/comment form. Written comments and reviewer identity are not exposed in discovery.
- Full backend suite passes: 41 tests, 0 failures/errors, including eligibility/authorization, idempotent retry, conflicting resubmission, and discovery rating aggregation. Mobile ESLint, TypeScript, and Expo web export pass; discovery and booking bundles include the rating UI and review form.

## 2026-11-09 — support case intake and audited staff workflow
- Added V12 support tickets, immutable conversation messages, and append-only status events. Users can open a case with or without a booking reference; booking references are validated against participant membership.
- Ticket threads are visible only to their opener and authorized SUPPORT/ADMIN staff. Staff queue is limited to open/in-review cases; staff can reply, assign themselves, resolve, close, or reopen with a required audit note. User replies reopen resolved/closed cases.
- Added mobile support screen, account entry point, and booking-linked entry points in driver history and owner portal. The user can view/reply to own cases; administrators use the versioned staff API.
- Full backend suite passes: 45 tests, 0 failures/errors, including ticket access controls, booking-participant validation, staff-only queue/actions, status transitions, assignment/status audit events, and user reopen behavior. Mobile ESLint and TypeScript pass; Expo web export includes the support route.

## 2026-11-09 — confirmed-booking directions handoff
- Added an `Open directions` action beside the private address in driver booking history. It opens a universal Google Maps directions URL through React Native Linking, which hands off to the installed maps app or browser.
- The control renders only when the participant booking response includes an exact address, which the backend returns only for confirmed/session-stage bookings. The address is selectable for copy fallback if no map handler opens.
- No maps SDK, API key, new permission, or continuously routed-distance claim was added. In-app map search, provider-backed routing/ETA, notifications, offline caching, and freshness indicators remain outstanding.
- Mobile ESLint, TypeScript, and Expo web export pass; the booking bundle includes the directions handoff. No backend behavior changed.

## 2026-11-09 — owner schedule freshness and source disclosure
- Nearby discovery now returns the `charger_availability.created_at` timestamp as `ownerConfirmedAt`; results identify that availability is a schedule posted by the owner, not live charger telemetry.
- Discovery cards show the schedule confirmation time and explicitly say live charger status is unavailable. Existing time-window matching and booking gates are unchanged.
- Full backend suite passes: 45 tests, 0 failures/errors; discovery tests assert that the owner-confirmation timestamp is present and current for a newly posted window. Mobile ESLint, TypeScript, and Expo web export pass. PostgreSQL/PostGIS query execution remains outstanding.

## 2026-11-09 — stale discovery results and offline booking guard
- Discovery API echoes the vehicle model year used in the search so the client can detect when current filters no longer match the last successful result set.
- The mobile screen retains its last successful result set on refresh failure, marks it stale after five minutes, when the filters change, or while a refresh fails, and disables booking until a fresh successful query returns. A stale timestamp and refresh instruction remain visible.
- This is in-memory fallback only; app restart loses the prior results. Persistent offline cache, background refresh, push notifications, and a user-tunable freshness SLO are still outstanding. The five-minute threshold is a development default, not a measured service guarantee.
- Full backend suite passes: 45 tests, 0 failures/errors; discovery contract test checks the echoed vehicle model year. Mobile ESLint and TypeScript pass, and Expo web export includes the revised discovery card and freshness banner. Docker is unavailable, so PostgreSQL/PostGIS execution remains unverified.

## 2026-11-09 — account deletion and personal-data redaction
- Added `DELETE /api/v1/me/account` with a typed confirmation in the account screen. Deletion is blocked while active bookings, payment reconciliation, or disputes exist; staff accounts require staff offboarding.
- The service revokes sessions, clears direct profile identifiers, deactivates and scrubs charger listings and private coordinates, removes unused vehicles, and redacts account-authored review, booking-event, and support text. Booking/payment/audit rows remain linked to a phone-free tombstone account for history and reconciliation; this is pseudonymization, not full physical erasure. Retention policy/legal basis still requires review.
- Mutating listing, booking review/create, support, and garage creation paths lock and require an active account to prevent post-deletion writes.
- Two focused lifecycle tests pass. Full backend suite passes: 47 tests, 0 failures/errors. Mobile ESLint, TypeScript, and Expo web export pass. The V13 PostgreSQL migration is not yet executed against Postgres because Docker Desktop is unavailable, so migration syntax/constraints and real FK behavior still need database verification.

## 2026-11-09 — mobile staff listing review
- Exposed server-loaded account roles in the authenticated profile and session payload; the account screen shows a staff review entry only for ADMIN accounts.
- Added a mobile review queue showing submitted charger details, owner attestations, coarse location, and price. Staff must enter a reasoned note before approve/reject; the existing API enforces ADMIN authorization and appends an audit event. Approval leaves the listing paused.
- The workflow still lacks photo/electrical/property evidence capture and a dedicated staff evidence viewer, so an admin decision is not equivalent to an electrical safety inspection. Those operational checks remain a production requirement.
- Full backend suite passes: 47 tests, 0 failures/errors. Mobile ESLint, TypeScript, and Expo web export pass; export includes the new `/admin` route. Live PostgreSQL migration execution remains unavailable because the Docker engine pipe is absent and no local PostgreSQL client is installed.

## 2026-11-09 — local PostGIS demo and migration verification
- Docker Desktop became available. Started the repository PostGIS 16.4 container on host port 5433 because the host PostgreSQL service already occupies 5432. Applied and validated all 13 Flyway migrations against PostgreSQL/PostGIS.
- The first real migration run found V5’s GiST expression index was rejected by PostgreSQL near the geography cast. Added the expression parentheses to V5; Flyway then applied V5–V13 successfully. This migration has not been released; existing deployments that already ran V5 would need a checksum-safe forward migration rather than editing V5.
- Local API startup then exposed that the JDK’s Windows NIO selector could not establish its loopback pipe in this environment. Added a dev-profile-only Tomcat NIO2 connector; the backend now starts on 8080. Production connector configuration is unchanged.
- A live OTP request exposed PostgreSQL JDBC rejecting `Instant` bound with `setObject`. Added explicit `Timestamp` conversion for OTP JDBC parameters. Verified development OTP, authenticated profile, and charger listing creation/readback against PostgreSQL. A synthetic local-only account `+919000000011` now owns a fictional `PENDING_REVIEW / PAUSED` listing; no technical specifications or compatibility are claimed.
- Expo Web is live at `http://localhost:8081`; backend health is `http://localhost:8080/api/v1/health`. The discovery screen was displayed in the browser. `docs/live-demo.md` documents startup, test steps, and demo limits.
- Full backend suite passes: 47 tests, 0 failures/errors. Mobile ESLint and TypeScript pass. Remaining demo/product gaps include no authoritative catalogue records, no verified compatible bookable charger, and the still-unimplemented physical/electrical evidence workflow.

## 2026-11-09 — PostgreSQL timestamp and discovery round-trip
- A review of the live PostgreSQL run found direct `Instant` JDBC parameters remained in listing availability, discovery, and booking queries/updates. Converted those values explicitly to JDBC `Timestamp` with the shared `JdbcTimes` helper; nullable booking transition timestamps remain supported.
- Full backend Maven suite passes: 47 tests, 0 failures/errors.
- Against the local PostgreSQL 16/PostGIS API, created and read an availability window for the synthetic demo listing, then ran a real `ST_DWithin` discovery query that returned the listing. A temporary catalogue fixture was `UNVERIFIED`, so discovery correctly returned `UNKNOWN` compatibility and `bookable=false`. The fixture was deleted and the listing restored to `PENDING_REVIEW / PAUSED` afterward.
- This verifies PostgreSQL timestamp binding for availability and PostGIS discovery. Booking creation, lifecycle transitions, payment callbacks, and row-lock behavior still need PostgreSQL-backed verification; this check did not create a booking.

## 2026-11-09 — UI-first map-led discovery pass
- Reworked the discovery home into a map-led layout with an explicitly schematic preview; it does not claim to show live map tiles or charger coverage. Existing search, compatibility, freshness, and booking eligibility logic remains in place.
- Added a shared four-item primary navigation bar for Explore, Bookings, Host, and Account, reused across the discovery, booking, owner, and account screens.
- Mobile ESLint and TypeScript pass. Expo web export bundles the updated route set, and the live home page shows the new panel and navigation. The project still needs UI completion across onboarding, support/admin flows, and native device review before moving back to backend expansion.
- Live map tiles/interactions, route search, and charger evidence capture remain outstanding.

## 2026-11-09 — account and onboarding UI pass
- Added a welcome panel that explains the sign-in → vehicle → discovery path, clearer phone and code steps, and stronger local-only OTP messaging without changing authentication behavior.
- Reworked the empty garage state to explain why a catalogue vehicle is needed before compatibility search, and clarified that OTP completion is not identity verification.
- Mobile ESLint and TypeScript pass. The account route rendered in the live Expo Web app with the new onboarding flow and shared navigation. Authoritative vehicle data and production SMS verification remain unavailable.
- UI-first work remains active; driver booking, owner, admin, and support visual review plus Android/iOS layout checks are still outstanding before backend expansion resumes.

## Current feature status
- Done: Milestone 1 product and architecture documents.
- Partial: Milestone 2 repository/app/backend foundation and catalogue schema; Milestone 3 backend and Expo development auth/session, profile, garage, catalogue reads, and evidence-based compatibility assessment; Milestone 4 owner listing submission, safety/review gate, staff mobile review queue, availability, PostGIS discovery, anonymized ratings, and a schematic map-led home; Milestone 5 expiring booking requests, owner decision, overlap protection, cancellation, idempotency, audit history, signed mock payment, two-party session confirmations, driver reviews, and mobile driver/owner workflows; Milestone 6 mock-only payment confirmation; Milestone 7 confirmed-booking directions, owner schedule freshness disclosure, and in-memory stale-result guard; Milestone 8 audited support case workflow and pseudonymizing self-service account deletion.
- Not implemented: production OTP delivery/verification, authoritative catalogue entries, consent workflow, charger evidence capture/electrical review, live map tiles/interactions/routing, recurring availability and blackouts, real payment provider and actual financial ledger, real refunds/disputes/payouts, staff web console/offboarding, operational evidence/attachment handling, push/provider notifications, persistent offline cache/background refresh, finalized retention schedule, and provider integrations.
- Production blockers: external provider/data onboarding, legal/electrical/insurance operations, PostgreSQL-backed booking lifecycle and row-lock verification, Android/iOS builds, production hosting/observability, and a fresh npm dependency audit.


## 2026-11-09 — driver booking and owner workflow UI pass
- Reworked the booking history page to explain request → owner approval → payment, distinguish requests from confirmed bookings, and give signed-out and empty states clear next actions. Booking cards now pair lifecycle statuses with a plain-language next step.
- Reworked the owner page around the submission → staff review → availability workflow, grouped listing fields by purpose, clarified private address and safety attestations, and added state-specific guidance for listings. Existing API behavior and payment/session gates are unchanged.
- Mobile ESLint and TypeScript pass. The live Expo Web `/bookings` and `/owner` routes render the updated flows. Backend behavior was not changed in this UI pass.
- Remaining UI-first work: visually review support/admin routes and Android/iOS layouts, then resume backend/product gaps listed below.

## 2026-11-09 — support and staff access UI pass
- Clarified the signed-out support state with a direct account action and an explanation of what account access enables.
- Added a dedicated admin sign-in gate with a route back to the account screen. The review queue empty state now appears only after an authenticated staff queue loads, while staff-only authorization remains API-enforced.
- Mobile ESLint and TypeScript pass. Live Expo Web confirmed the support sign-in card and admin access gate; the authenticated staff queue still needs a staff account for end-to-end visual review.
- A 390 × 844 responsive Expo Web preview of support, staff access, bookings, and owner screens showed readable single-column layouts and usable full-width actions. This is browser viewport evidence only; Android/iOS device builds and native interaction review remain outstanding.
- The live demo API health endpoint returned HTTP 200 during this pass. The main Expo Web discovery screen remains open at `http://localhost:8081/`.

## 2026-11-09 — appearance preferences UI pass
- Added app-wide system, light, and dark appearance modes, with native appearance override and local persistence through SecureStore on native platforms and browser localStorage where available. Added an account-linked Settings route; notification delivery remains clearly marked in development.
- Updated discovery, bookings, owner, support, admin, account, and primary tab styles for dark mode. The schematic discovery map now uses dark surfaces and roads as well.
- Live Expo Web review confirmed the settings selection and light/dark/system appearance across settings and discovery. The embedded browser does not expose `window.localStorage`, so web persistence could not be confirmed in that environment; the UI now describes the platform-storage condition accurately. Native preference persistence still needs device verification.
- Final `npm run lint`, `npx tsc --noEmit`, and `npx expo export --platform web` all passed. Android/iOS build and device review remain outstanding.

## 2026-11-09 — owner charger catalogue UI pass
- Connected the owner listing form to the existing charger-manufacturer and charger-model catalogue endpoints. Owners can choose a catalogue model or submit the physical label details for manual review; the form explains that manual identification does not establish compatibility and unverified equipment is not bookable.
- Live Expo Web sign-in with the documented development account succeeded. The owner route loaded the charger catalogue from the API and showed its real empty state (no charger manufacturers seeded), with the manual review path available. The existing demo listing remained unchanged.
- Mobile `npm run lint`, `npx tsc --noEmit`, and `npx expo export --platform web` pass. Thirty-eight backend unit tests across auth lifecycle, booking, compatibility, discovery, listing, payments, and support also pass. Spring context tests were excluded from this run after Mockito's dynamic agent attach hit a Windows named-pipe error; those context tests still need a successful run.
- UI-first work remains: native Android/iOS layout and persistence review, an authenticated staff queue walkthrough, and final review of remaining responsive screens. The live map and physical charger evidence capture remain product gaps.

## 2026-11-09 — discovery list and schematic map UI pass
- Added List/Map switching for nearby search results. The schematic result map plots numbered approximate locations within the search radius; selecting a marker opens its existing charger details card, and List remains available for comparison. Labels state that streets are not live and points are approximate.
- Extracted the marker projection and added four Node built-in tests for center placement, direction, bounds, and tiny radii. The active demo has no verified catalogue vehicle or bookable charger, so a populated map-marker interaction could not be exercised against live results; the projection unit tests cover coordinate behavior.
- Mobile lint, TypeScript, four map-projection tests, and web export are rerun for this UI change. Android/iOS device review, authenticated staff queue review, live provider map tiles, and physical charger evidence remain outstanding.

## 2026-11-09 — native ChargeShare branding and config validation
- Replaced the Expo starter artwork in the app icon, iOS icon, Android adaptive foreground/monochrome/background, Web favicon, and splash screen with a consistent forest-green, mint, and lightning/location mark. Added an SVG mark and dependency-free Java2D asset generator (`npm run generate:brand-assets`) so the raster sizes can be regenerated locally.
- Updated SDK 58 Expo config to use the ChargeShare iOS icon, matching Android adaptive background color, and a pale splash background with a larger standalone mark. Public config resolves SDK 58 with the expected asset paths. Expo SDK docs recommend a 1024 × 1024 app icon and the splash-screen config plugin for CNG.
- Mobile ESLint, TypeScript, four map projection tests, and Expo Web export pass. Native Android/iOS rendering was not verified because this workstation has no Android SDK/adb/emulator or EAS CLI; iOS native builds need macOS/Xcode. Store-specific package/bundle identifiers remain to be selected.

## 2026-11-09 — restore the live local demo
- Restarted the named PostGIS 16.4 container using its existing data volume on host port 5433, and started the Spring API on 8180 plus Expo Web on 8090 because this workstation's 8080/8081 ports are unavailable.
- API health returns HTTP 200/UP; Flyway validated all 13 migrations. A read-only charger catalogue request returned the actual empty catalogue, and the Web origin's CORS preflight returned HTTP 200. No fake vehicles or bookable chargers were added.
- The demo is open at `http://localhost:8090/`; the backend health endpoint is `http://localhost:8180/api/v1/health`. The browser currently shows the signed-out discovery screen; authenticated end-to-end booking/staff flows and native device UI still need review.

## 2026-11-09 — local date and time controls
- Replaced raw `YYYY-MM-DDTHH:mm` text boxes in discovery search and owner availability with date/time controls. Web uses the browser's `datetime-local` input; iOS and Android use the SDK 58 `@expo/ui` date/time picker. Values are still stored as local minute-precision strings and converted to UTC ISO timestamps at the existing API boundary.
- Extracted local date-time parsing/formatting and added round-trip and invalid-date tests. Mobile lint, TypeScript, six unit tests, and Expo Web export pass.
- Expo SDK 58 documents the `@expo/ui` picker for Android/iOS and its dialog presentation on Android. Native picker behavior still needs device review because no Android SDK/emulator or iOS build environment is available here.

## 2026-11-09 — cross-platform API host resolution
- Fixed the native development API default so Android/iOS use the host address Expo supplies in `Constants.expoConfig.hostUri`, with a separately configurable API port. Web development continues to use localhost. Preview/release builds now require an explicit `EXPO_PUBLIC_API_URL`, preventing a packaged app from silently trying to call its own localhost.
- Added five resolver tests for explicit URLs, Web/native development, missing release config, and invalid ports. Mobile lint, TypeScript, 11 unit tests, and Web export pass; the live Web/API demo still loads and the CORS preflight remains successful.
- Expo SDK 58 documents `expoConfig.hostUri` as the resolved app config with the development server's config. Native device routing still needs review on an Android/iOS device.

## 2026-11-09 — custom control accessibility pass
- Added a spoken label and loading/disabled state to the discovery map's location control, radio-group semantics and selected states to charger reviews, and button labels/selected state to support-ticket rows. Added explicit labels to the date/time modal's Cancel and Done actions.
- Reviewed the live Expo Web discovery screen at `http://localhost:8090/`; it renders with the expected signed-out guidance and bottom navigation. After the shell sandbox denied local socket inspection, an approved read-only health check confirmed `http://localhost:8180/api/v1/health` returns `UP`; Docker Compose reports PostGIS healthy on port 5433.
- Mobile ESLint, TypeScript, all 11 unit tests, and `npx expo export --platform web` pass. Native screen reader behavior and platform-specific date/time picker accessibility still require device review.

## 2026-11-09 — live demo walkthrough and data-state verification
- Added a UI-to-API walkthrough to `docs/live-demo.md` describing the discovery, account, owner, booking, support, and staff routes and their current gates.
- Rechecked the running API: health is `UP`; vehicle and charger manufacturer catalogues both return zero rows. This confirms why garage compatibility search and an end-to-end booking cannot currently be demonstrated without verified seed data and a staff reviewer.
- This documentation pass made no application or database changes. No verified catalogue facts or bookable listings were fabricated.

## 2026-11-09 — UI phase review and handoff status
- Reopened the live Web app and reviewed the signed-out account, bookings, owner, support, and staff access screens. Each route presents its next step or access gate; the existing discovery page and 390 × 844 responsive reviews remain documented.
- Marked UI implementation complete for Web/shared screens, with Android/iOS device review and authenticated staff-queue review still pending. Per the requested sequence, no new backend milestone work was started in this pass.
- The most recent app checks remain mobile lint, TypeScript, 11 unit tests, and Web export passing. This pass changed documentation only.

## 2026-11-09 — Expo UI exit checks
- `npx expo-doctor` passed all 20 checks. Re-ran mobile ESLint, TypeScript, all 11 unit tests, and the static Web export; all passed.
- Confirmed the workstation still has no Android SDK/adb/emulator, EAS CLI/token, or selected iOS bundle/Android package identifiers. Native UI/build acceptance therefore remains an environment prerequisite; Web UI implementation and review are complete.
- No backend milestone work was started, preserving the requested UI-first sequence.

## 2026-11-09 — radio control accessibility state
- Updated vehicle selection, search radius, review stars, and support categories to expose radio checked state; support categories now announce as one labeled radio group. This aligns screen-reader state with the React Native radio role.
- Mobile ESLint, TypeScript, all 11 unit tests, and Web export pass. React Native accessibility docs specify `accessibilityState.checked` for checkable controls and the `radio`/`radiogroup` roles.
- Native VoiceOver/TalkBack behavior still needs device validation.

## 2026-11-09 — rendered Web radio review
- Opened the live `/settings` route after the accessibility change. The accessibility tree exposes the appearance choices as radio buttons, and the selected option is visibly identified in the rendered UI.
- This confirms the shared screen and Web role mapping at the route level; it does not verify native VoiceOver/TalkBack announcements or the authenticated support-category and booking-review controls.


## 2026-11-09 — account-scoped UI state reset
- Cleared account-specific bookings, support conversations, and owner listing/form state when the signed-in token changes. Async reads and mutations now ignore results from a previous account, preventing stale private data or messages from appearing after an account switch.
- Mobile ESLint, TypeScript, all 11 unit tests, and `npx expo export --platform web` pass. Native account-switch behavior still needs device review.
- This remains a UI follow-up; backend milestone work is deferred until requested.

## 2026-11-09 — restore the live UI/API demo on available ports
- Started PostGIS 16.4, the Spring API on port 8181, and Expo Web on port 8092 after ports 8090 and 8180 were occupied by unrelated processes. Flyway validated all 13 migrations; the API connected to PostgreSQL and returned `UP`; the browser rendered the signed-out discovery UI.
- Updated README, live-demo instructions, and roadmap with the current URLs and matching CORS/API port configuration.
- Demo UI and backend are available locally. Verified catalogue data is still empty and no compatible bookable charger or authenticated staff flow is available; no product data was fabricated.

## 2026-11-09 — owner earnings and payout disclosure
- Added an owner-portal section that explains earnings, platform fees, payout methods, and settlement status are not connected in this development demo; it explicitly says payments are simulated and money is not transferred.
- No earnings figures or payout states are fabricated. Provider-backed accounting and payout work remains for the later backend phase.

## 2026-11-15 — PostgreSQL booking and payment lifecycle verification
- Expanded the opt-in PostgreSQL integration suite to five tests and applied all 13 Flyway migrations to an isolated PostgreSQL 16.4 database. Checks cover one-winner concurrent overlap protection, idempotency, owner acceptance, cancellation and rebooking, expiry auditing, signed payment callback idempotency, two-party session completion, and one-time reviews.
- Verification: all five PostgreSQL integration tests passed. The regular backend suite passed 47 tests with the five opt-in PostgreSQL tests skipped. The disposable database uses a dedicated login and its fixture rows are cleaned up after each test.
- Restored the local demo on the correct Docker-mapped PostgreSQL port: API health and Expo Web home both returned HTTP 200 (API 8181, Web 8092, PostGIS 15432).
- Real provider settlement, refunds, and disputes remain outside the development simulation.

## 2026-11-15 — sourced compatibility seed and live discovery walkthrough
- Added Flyway V14 with a source-backed starter catalogue: JSW MG Motor India Comet EV Executive, model year 2024, and the Statiq 3.3 kW Portable EV Charger. The MG brochure supports the 17.3 kWh battery, Type 2 connection, and 3.3 kW charging facts; Statiq's product page supports its 3.3 kW Type 2 AC output; IEC 62196-2:2025 is recorded as the connector standard evidence. V14 records the three separate source roles for each compatibility rule.
- Compatibility API responses now include the supporting evidence sources. The live API returned a verified compatible match for the seeded pair. This is catalogue-level connector evidence only; it does not inspect a physical charger, installation, property permission, or electrical safety.
- Verification: regular backend suite passed 53 tests with six opt-in PostgreSQL tests skipped. The separate PostgreSQL 16.4 integration run passed all six tests. V14 applied to both the isolated `chargeshare_test` database and the live demo database.
- Launched the updated API at `http://localhost:8182` and Expo Web at `http://localhost:8093`. Signed into the synthetic account, added/selected the Comet, and searched with generic Hyderabad coordinates. Discovery correctly showed zero scheduled chargers because no physical listing is verified and available. No charger listing was fabricated.
- Mobile live demo review is Web-only. Native builds/review, real OTP/payment integrations, and a bookable physical charger remain open.

## 2026-11-15 — continuous integration gates
- Added `.github/workflows/ci.yml` for pushes, pull requests, and manual runs. Separate jobs run the Maven backend suite, the six opt-in PostgreSQL/PostGIS lifecycle checks against a disposable service database, and mobile ESLint, TypeScript, unit tests, and Expo Web export.
- Validated workflow YAML with the repository's `js-yaml` package and ran `git diff --check`. The remote workflow has not run yet because the GitHub repository has not been created/pushed.
- Updated mobile setup guidance to describe the current small sourced catalogue rather than an empty catalogue. Broader catalogue coverage and native Android/iOS release checks remain outstanding.

## 2026-11-15 — Java 21 Mockito agent and current suite rerun
- Configured Maven Surefire to start Mockito as a test JVM agent. Java 21 restricts dynamic self-attachment; the prior Windows test attempt stalled after Mockito/Byte Buddy reported an attach-pipe error. The explicit agent configuration resolves the managed `mockito-core` artifact from Maven's active local repository.
- Verification: backend suite passed 53 tests with six opt-in PostgreSQL checks skipped; the separate PostgreSQL 16.4 run passed all six checks. Mobile ESLint, TypeScript, all 11 unit tests, and Expo Web export also passed in this run.

## 2026-11-15 — production profile configuration guard
- Removed local database credentials and localhost CORS defaults from the base API profile. Moved those defaults to `dev`; H2 test settings remain in `test`. Production now requires database URL/username/password and explicit CORS origins, and fixes development OTP/mock payments off. Error responses omit messages and stack traces.
- Verification: regular backend suite passed 53 tests with six PostgreSQL-only tests skipped; the separate PostgreSQL 16.4 suite passed all six. Running the production profile without database settings exited during startup rather than falling back to local credentials.

## 2026-11-15 — backend container and production HTTP guard
- Added a multi-stage backend image using Temurin 21, running as UID/GID 10001, plus a GitHub Actions image build gate.
- Built the image locally and smoke-checked the production profile against local PostgreSQL: health returned UP, the configured CORS preflight was accepted, and development OTP/mock-payment flows were unavailable.
- Converted the production-profile regression check to exercise the real embedded HTTP server. The full backend suite passed: 53 tests, 0 failures/errors, 6 opt-in PostgreSQL tests skipped. The initial sandbox run could not start Tomcat's loopback probe; the same suite passed when run with local networking enabled.
- `git diff --check` passed. Remote workflow execution still awaits publishing the repository.

## 2026-11-15 — Playwright setup and frontend quality audit
- Added Playwright Test + Chromium, desktop/mobile Chromium project configuration, and signed-out route/auth-profile e2e coverage; TypeScript and ESLint passed. The first local run exposed warm Metro server timing and route/session loading behavior; an isolated clean-cache run rendered the signed-out routes and OTP form, while the main test run remains incomplete and A9 is blocked pending a complete green rerun.
- Captured desktop and 390 × 844 discovery screenshots in `docs/screens/`.
- Lighthouse 13.6.0 on the local discovery screen: mobile 61/95/100/80 and desktop 79/95/100/80 (Performance/Accessibility/Best Practices/SEO). These miss the >=90 performance and SEO gates; A8 remains blocked after its one retry.
- Mobile lint (including e2e files), TypeScript, 11 unit tests, and Expo Web export passed after adding the Playwright setup.
- Registered GitHub, Playwright, Context7, and workspace-scoped Filesystem MCP servers in Codex. GitHub CLI 2.104.0 is installed; the first device auth flow did not persist (`gh auth status` reports no login).
- GitHub device auth completed on the second flow. The existing public `JanardhanPavan/ChargeShare` repo had no branches; `origin/master` was created and commits through `3abf9be` pushed after a seven-commit Gitleaks history scan found no leaks. The main Expo server still returns `unknown module "59"` on `/bookings`; a clean isolated server on 8094 rendered the OTP and signed-out route screens.
## 2026-11-28 — charger management and discovery completion
- Added owner-only listing detail read/update routes. Edits require the existing physical-charger and safety attestations, refuse live bookings, and return the listing to `PENDING_REVIEW`/`PAUSED`; the public detail route omits exact location and private address while returning model, connector, standard, specification, and future availability data.
- Availability can be removed only while future and unreferenced by booking history. Staff review queue now shows catalogue manufacturer/model/revision rather than an opaque model UUID.
- Reworked nearby discovery to apply PostGIS `ST_DWithin`, duration and optional price/model filters before calculating totals and page boundaries. Added bounded offset pagination and deterministic `DISTANCE`, `PRICE`, `RATING`, and `AVAILABILITY` sorting. Mobile search now supports price filtering, sorting, load-more, and on-demand charger details.
- Backend regular suite passes 59 tests with 7 opt-in PostgreSQL integration tests skipped; focused listing/discovery tests pass. Mobile lint and TypeScript pass. The opt-in PostGIS integration test is included, but this Windows workstation's `localhost:5432` resolves to its separate PostgreSQL 18 service, so the Docker PostGIS test could not authenticate from the Maven host process. The unit and API suites remain green; execute the opt-in PostgreSQL job through CI/Compose networking for live query acceptance.

## 2026-11-28 — booking and session lifecycle verification
- Prevented a confirmed session from starting before its reserved start time or at/after the reserved end time; both participants still have to confirm arrival, and both completion confirmations remain required.
- Added regression coverage for premature and late starts. Full backend suite: 60 tests, 0 failures/errors, 7 opt-in PostgreSQL tests skipped.
- Tried the opt-in suite against a disposable database in the healthy Compose PostGIS container. The host JDBC connection reached a different PostgreSQL server on port 5432 and rejected the test role; the temporary Compose database was removed and the existing test role credential restored. Real PostgreSQL lifecycle acceptance remains to rerun through Compose/CI networking.
- The requirements mention cancellation but defer its commercial policy. Current safe behavior allows driver cancellation before payment confirmation; post-payment cancellation/refund behavior remains unimplemented until policy is defined.

## 2026-11-28 — booking concurrency and authorization regressions
- Added concurrent same-key booking retry coverage (one created reservation, one idempotent replay) and concurrent two-party session completion coverage (one terminal event, both confirmations persisted), in both H2 service tests and the opt-in PostgreSQL lifecycle suite.
- Added outsider checks proving nonparticipants receive not-found responses for booking details, event history, owner decisions, cancellation, session confirmation, and reviews, without changing booking state or creating events/reviews.
- Full backend suite passes 65 tests with 9 opt-in PostgreSQL tests skipped. The PostgreSQL race cases compile and will execute in the Compose/CI integration environment.

## 2026-11-28 — payment tracking, notifications, and sandbox preparation
- Added driver-only payment status reads; failed attempts remain retryable under a new key while the payment deadline is valid. Capture/failure/late-success changes publish deduplicated transactional inbox notices; the mobile API types now include payment and notification reads.
- Added V18 idempotent refund-request storage without a refund endpoint or money movement because eligibility, timing, fees, and dispute rules are deferred. V19 adds the user-scoped notification inbox.
- Added an opt-in Razorpay Test Mode client for paise-denominated order creation and constant-time checkout/raw-webhook HMAC verification. It is disabled by default, only available in dev/test, rejects non-`rzp_test_` IDs, and is not selected by checkout. Secrets remain server-side; no credentials were added.
- Payment and Razorpay sandbox regressions cover failed retry, payment status authorization, altered duplicate event IDs, concurrent duplicate webhook delivery, deduplicated notification publication, test-key validation, and raw-body signature verification. Live Razorpay checkout and refund processing remain unconfigured.
- Full backend suite passes 72 tests with 10 PostgreSQL tests skipped by default; mobile lint and TypeScript pass. Then ran all 10 opt-in lifecycle tests against a disposable PostgreSQL 16.4/PostGIS 3.4 database on port 15432: all passed, including fresh V1–V19 migration application. The temporary database container was removed.
