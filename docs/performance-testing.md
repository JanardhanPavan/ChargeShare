# Integration and performance test runbook

## Backend and contract suite

Run the default Spring Boot suite (unit, MockMvc API, auth/security, payment and rate-limit tests) from `services/backend`:

```powershell
mvn -B test
```

The opt-in PostgreSQL suite performs real PostGIS queries and booking/payment concurrency checks. Point it only at a disposable database whose schema may be migrated. The test fixtures are inserted and removed by each test:

```powershell
$env:CHARGESHARE_POSTGRES_TEST_URL = 'jdbc:postgresql://127.0.0.1:15432/chargeshare_test'
$env:CHARGESHARE_POSTGRES_TEST_USERNAME = 'chargeshare_test_runner'
$env:CHARGESHARE_POSTGRES_TEST_PASSWORD = 'local-test-password'
mvn -B '-Dchargeshare.postgres.integration=true' test
```

The application test also checks that the generated OpenAPI document contains the routes consumed by the mobile API client.

## Desktop and mobile browser E2E

Start a disposable PostGIS database and the backend with the `dev` profile, development OTP enabled, mock payments enabled, and CORS allowing `http://localhost:8093` and `http://127.0.0.1:8093`. The full marketplace journey adds and removes synthetic user/listing rows directly in this test database, so never point its credentials at a shared or production database. Start Expo web with `EXPO_PUBLIC_API_PORT` set to the backend port and `EXPO_PUBLIC_MOCK_PAYMENTS=true`. Then run from `apps/mobile`:

```powershell
$env:CHARGESHARE_WEB_URL = 'http://localhost:8093'
$env:CHARGESHARE_API_BASE_URL = 'http://127.0.0.1:8182/api/v1'
$env:CHARGESHARE_POSTGRES_TEST_URL = 'jdbc:postgresql://127.0.0.1:15432/chargeshare_test'
$env:CHARGESHARE_POSTGRES_TEST_USERNAME = 'chargeshare_test_runner'
$env:CHARGESHARE_POSTGRES_TEST_PASSWORD = 'local-test-password'
npm run test:e2e
```

Playwright runs both the 1440 × 900 desktop browser and 390 × 844 mobile viewport. Global setup waits for the Expo client bundle before the UI assertions begin, including on cold Metro starts. For E2E only, start Expo with `CHARGESHARE_E2E_SINGLE_PAGE=true` to bypass the development server's static-rendering path; regular production exports retain their configured output mode. Set `CHARGESHARE_API_BASE_URL` to the local API and the three PostgreSQL variables to the same disposable database used by the API. The auth UI uses development OTP; the end-to-end payment flow uses only the local mock provider.

## k6 local baseline

The baseline measures the public health/readiness API at a small fixed load. It is for local regression comparison, not a capacity or production SLO claim. Start the local API first, then run:

```powershell
k6 run tests/performance/health-baseline.js
```

Set `BASE_URL` to target another local API port. The run ramps to five virtual users, holds for twenty seconds, then ramps down. Thresholds require under 1% failed requests and a p95 latency below 500 ms.
