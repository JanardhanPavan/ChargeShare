# Security, privacy, and safety

## Access and trust
Clients are untrusted. Spring Security validates 15-minute HS256 access JWTs and verifies their current session hash and revocation state in PostgreSQL; server records determine roles and ownership. Refresh tokens are random, one-use, rotated, stored only as SHA-256 hashes, and expire with the 30-day session. Reuse of an already-consumed refresh token revokes the session family. Authorize every object operation. Store tokens using platform secure storage. Development OTP is local-only, prominently labeled, rate-limited and never a production fallback. Production SMS OTP is sent and checked by Twilio Verify when configured, and remains short-lived and attempt-limited; provider setup and secret configuration are deployment requirements. Phone verification proves phone control, not legal identity. Native biometric unlock protects a local device session; biometric data is never sent to ChargeShare and does not establish legal identity. Manual vehicle specifications are unverified user claims and cannot establish compatibility. Admin permissions are narrow and audited. Rate-limit OTP, discovery, booking, uploads and callbacks.

## Data
Minimize collection; restrict exact owner location, contact, identity evidence and payout references. Store exact and approximate coordinates separately; reveal access details after justified booking authorization. Redact OTPs, tokens, payment and personal data from logs. Define retention, deletion and consent workflows. TLS and managed encryption/backups are production requirements. Inject secrets at runtime; never bundle or commit them. Validate uploads by size/type/content.

## Booking and payments
Validate transitions server-side and append audit events. Use database overlap protection and idempotency. Verify webhooks against raw bytes, deduplicate events, reconcile delayed/out-of-order callbacks. Payment initiation alone never confirms a booking. External side effects need recovery/outbox design. Mock payment is explicitly simulated.

## Marketplace safety and India review
Verification is operational review, not certification. Record owner authorization, equipment identity, evidence metadata, decision and safety review. Do not claim an installation is safe/legal based on a form. Before paid pilot, obtain qualified review for electrical suitability, property permission, permitted activity, insurance/liability, incident response and consumer terms.

Design for data minimization, clear purpose/consent, access/correction/deletion, retention, processor controls and incident response. Applicability of India''s Digital Personal Data Protection framework and other laws needs qualified counsel; this is not a compliance determination. Payment onboarding, settlement, tax, refunds and consumer protection also need professional/provider review.

### Current account deletion behavior

`DELETE /api/v1/me/account` blocks while the account is involved in an active booking, pending payment reconciliation, or dispute. Otherwise, it revokes all sessions; removes the phone, display name, and roles; deactivates and scrubs owner listings and private coordinates; clears vehicle labels and removes unreferenced vehicles; and redacts account-authored support messages, support event notes, reviews, and booking event notes. Booking/payment/audit records and vehicle references needed by booking history remain attached to a phone-free tombstone user. This is pseudonymization, not physical erasure of all historical records. Staff accounts require a future staff offboarding workflow. The retention schedule and legal basis for retained records still need product/legal review.

## Verification
Test authorization, ownership, validation, compatibility, transitions, brute-force limits, duplicate requests, forged callbacks, private-coordinate exposure, stale availability and recovery. Add dependency/secret scans, threat review, backup restore drills and payment/booking failure alerts before public pilot.

