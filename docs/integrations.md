# Integrations and MCP

## Provider and plugin status

No third-party service has been selected. The mobile/backend scaffolds currently use registry dependencies for Expo, Spring Boot, PostgreSQL/PostGIS, Redis, Flyway, and secure token storage. A development-only mock payment provider exercises callback signing and booking confirmation; it moves no money and is disabled in the production profile. Maps/routing, production OTP/SMS, real marketplace payments/payouts, and push notifications are deferred until coverage, terms, cost, onboarding, and pilot requirements are assessed. Do not install vendor-specific SDKs before that decision. No Codex app plugin is required to build or run the ChargeShare product at this stage.

## MCP decision

An MCP server is not required for the marketplace app, its mobile client, or its backend APIs. MCP is useful only if an AI assistant or developer agent should query controlled ChargeShare information or invoke support/admin tools. For the MVP, documented REST endpoints and OpenAPI are the direct integration boundary.

If an MCP use case is later approved:
1. Build a separate adapter that calls the authenticated versioned REST API; do not connect an AI tool directly to PostgreSQL.
2. Start with read-only catalogue/listing/booking-status tools. Return approximate location and only fields the caller is authorized to see.
3. Use the same server-side identity, object authorization, rate limits, and audit trail as the app. Never trust role/owner IDs supplied as tool arguments.
4. Treat booking/payment, refund, payout, address disclosure, account deletion, and admin mutations as high-impact; require explicit confirmation in the assistant workflow and enforce authorization in the API regardless.
5. Keep credentials in server-side secret storage, validate tool inputs, set timeouts, and return bounded responses with provenance/freshness.
6. Add integration tests for unauthorized access, private address leakage, replayed mutations, and forged tool arguments before enabling it.

A possible first MCP tool set would be `search_compatible_chargers` (approximate location, freshness and compatibility status), `get_booking_status` (authorized user only), and `get_vehicle_catalogue`. Do not expose payment instruments, OTPs, payout credentials, charger access codes, or unrestricted location history.

## Codex developer MCP setup

The user's Codex configuration now registers GitHub, Playwright, Context7, and Filesystem servers. The Filesystem server is restricted to `D:\ChargeShare`. These are development tools; the ChargeShare app itself does not depend on them.

- Playwright MCP runs with `npx @playwright/mcp@latest`; the app's local browser suite uses `@playwright/test` and `npm run test:e2e`.
- Context7 runs with `npx -y @upstash/context7-mcp@latest` for current library documentation.
- Filesystem MCP runs with `npx -y @modelcontextprotocol/server-filesystem D:\ChargeShare`, launched through `cmd /c` on Windows.
- GitHub MCP points to `https://api.githubcopilot.com/mcp/` and reads `GITHUB_PAT_TOKEN` from the user environment. Keep that token out of the repository. GitHub CLI authentication and the connected GitHub app integration are also available; a separate PAT is only needed to activate the configured GitHub MCP server.

