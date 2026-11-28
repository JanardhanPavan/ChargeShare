import type { FullConfig } from '@playwright/test';

/** Compile the Expo Router entry points before browser assertions start. */
export default async function globalSetup(config: FullConfig) {
  const baseURL = config.projects[0]?.use.baseURL ?? 'http://localhost:8093';
  if (typeof baseURL !== 'string') throw new Error(`Expected a web base URL, received ${String(baseURL)}`);

  for (const route of ['/', '/bookings', '/owner', '/account']) {
    const url = new URL(route, baseURL).toString();
    const deadline = Date.now() + 120_000;
    let lastError = 'The server did not return a response.';

    while (Date.now() < deadline) {
      try {
        const response = await fetch(url, { signal: AbortSignal.timeout(15_000) });
        if (response.ok) {
          await response.arrayBuffer();
          break;
        }
        lastError = `HTTP ${response.status} ${response.statusText}`;
      } catch (error) {
        lastError = error instanceof Error ? error.message : String(error);
      }

      await new Promise((resolve) => setTimeout(resolve, 500));
    }

    if (Date.now() >= deadline) {
      throw new Error(`Expo web route ${route} did not finish warming at ${url}: ${lastError}`);
    }
  }

  // Route responses warm Expo's server renderer, but Playwright still needs a
  // separate browser bundle. Wait for Metro to finish that first cold build so
  // UI assertions never race the development bundler.
  const root = await fetch(new URL('/', baseURL), { signal: AbortSignal.timeout(15_000) });
  if (!root.ok) throw new Error(`Expo root route returned HTTP ${root.status} at ${baseURL}`);
  const html = await root.text();
  const scriptPath = html.match(/<script\b[^>]*\bsrc="([^"]*entry\.bundle[^"]*)"/i)?.[1];
  if (!scriptPath) throw new Error(`Expo root route did not include the browser entry bundle at ${baseURL}`);
  const bundleUrl = new URL(scriptPath.replaceAll('&amp;', '&'), baseURL).toString();
  const bundleDeadline = Date.now() + 120_000;
  let bundleError = 'Metro did not return a response.';

  while (Date.now() < bundleDeadline) {
    try {
      const response = await fetch(bundleUrl, { signal: AbortSignal.timeout(30_000) });
      if (response.ok) {
        await response.arrayBuffer();
        return;
      }
      bundleError = `HTTP ${response.status} ${response.statusText}`;
    } catch (error) {
      bundleError = error instanceof Error ? error.message : String(error);
    }

    await new Promise((resolve) => setTimeout(resolve, 500));
  }

  throw new Error(`Expo browser bundle did not finish warming at ${bundleUrl}: ${bundleError}`);
}
