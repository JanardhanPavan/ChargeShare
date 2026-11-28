# ChargeShare mobile

Cross-platform React Native application using Expo SDK 58 and TypeScript. Discovery uses the backend radius/time search for active, verified private listings and reports schedule and compatibility separately. Device foreground location is optional; coordinates can be entered manually. The Account screen connects to development OTP, profile and vehicle garage endpoints. The owner screen supports listing submission, schedules and activation/pause.

## Get started

Install dependencies from this directory and start the development server:

```bash
npm install
npm start
```

In development, set `EXPO_PUBLIC_API_PORT` in `.env.local` if the API uses a non-default port (default: `8080`). Web uses localhost; native development resolves the computer's host address from Expo's runtime config and applies the API port. For preview/release builds, set `EXPO_PUBLIC_API_URL` to the complete API base URL ending in `/api/v1`; release builds intentionally do not fall back to localhost. The API must be reachable from each device. Configure the backend's `CHARGESHARE_CORS_ALLOWED_ORIGINS` for the browser origin when testing web.

To test account, owner, and simulated checkout flows, start Postgres/PostGIS and the backend with its `dev` profile plus `CHARGESHARE_DEVELOPMENT_OTP_ENABLED=true`. Set `EXPO_PUBLIC_MOCK_PAYMENTS=true` in `.env.local` only when you intentionally want the development payment simulator; the flag is ignored outside Expo development builds. Otherwise, the app never calls mock payment endpoints and clearly reports that checkout is unavailable. The OTP screen displays a local test code returned by the development API; it is not SMS and does not verify phone ownership. Mock checkout is simulated only and never moves money. Native sessions use Expo SecureStore. SecureStore targets Android/iOS/tvOS, so web sessions are held in memory only and end on reload instead of putting bearer tokens in browser local storage. Nearby search uses the Expo Location foreground permission only after the user taps “Use my location”; denied permission falls back to manual coordinates.

Use `npm run android` with Android Studio/SDK installed. Local iOS builds require macOS and Xcode.

Routes live in `src/app/` and use Expo Router. Discovery is `src/app/index.tsx`; driver booking requests are in `src/app/bookings.tsx`; account and garage are in `src/app/account.tsx`; listing and owner booking controls are in `src/app/owner.tsx`.

## Checks

```bash
npm run lint
npx tsc --noEmit
```

Map tiles, production OTP/SMS, real payment-provider checkout and push SDKs are deferred until providers are selected. In the `dev` profile, an owner-approved request can use a clearly labelled mock checkout; a signed simulated callback confirms the reservation without moving money. The shared catalogue currently includes a source-backed 2024 MG Comet EV Executive and Statiq 3.3 kW Type 2 AC example; broader vehicle and charger coverage remains limited. Verified-compatible listings can receive expiring owner-review requests.

See the [Expo SDK 58 documentation](https://docs.expo.dev/versions/v58.0.0/).

