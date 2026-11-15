## Current verification snapshot
- Backend regular suite: 53 tests, 0 failures/errors, 6 opt-in PostgreSQL tests skipped. Production-profile real HTTP checks passed with local networking enabled.
- PostgreSQL lifecycle suite separately passed all 6 integration tests.
- Mobile lint, TypeScript, 11 unit tests, and Expo Web export previously passed.
- Docker image build and local smoke check passed (non-root user, health UP, allowed CORS preflight accepted, production mock/OTP flows unavailable).
- GitHub Actions workflow defines backend, PostgreSQL, container build, and mobile/Web jobs; YAML was validated locally, remote run awaits repository publishing.
- Current change set has passing backend tests and `git diff --check`; commit this unit next.
