import { expect, test } from '@playwright/test';

test('signed-out driver and host routes explain the next step', async ({ page }, testInfo) => {
  const browserMessages: string[] = [];
  page.on('pageerror', (error) => browserMessages.push(error.message));
  page.on('console', (message) => {
    if (message.type() === 'error' || message.type() === 'warning') browserMessages.push(`${message.type()}: ${message.text()}`);
  });

  await page.goto('/');
  await expect(page.getByText('Find your next charge')).toBeVisible();
  await capture(page, testInfo, 'discovery');

  const navigation = page.getByRole('tablist', { name: 'Primary navigation' });
  await navigation.getByRole('button', { name: 'Bookings' }).click();
  await expect(page.getByText('Your bookings live here')).toBeVisible();
  await capture(page, testInfo, 'bookings');

  await navigation.getByRole('button', { name: 'Host' }).click();
  await expect(page.getByText('Sign in to submit a listing')).toBeVisible();
  await capture(page, testInfo, 'host');

  await navigation.getByRole('button', { name: 'Account', exact: true }).click();
  await expect(page.getByText('Get started with your number')).toBeVisible();
  await capture(page, testInfo, 'account');

  expect(browserMessages, browserMessages.join('\n')).toEqual([]);
});

test('driver signs in, updates profile, adds a catalogue vehicle, and searches availability', async ({ page }, testInfo) => {
  const browserMessages: string[] = [];
  page.on('pageerror', (error) => browserMessages.push(error.message));
  page.on('console', (message) => {
    if (message.type() === 'error' || message.type() === 'warning') browserMessages.push(`${message.type()}: ${message.text()}`);
  });

  await page.goto('/account');
  const phoneE164 = `+9199${String(Date.now()).slice(-8).padStart(8, '0')}`;
  await page.getByLabel('Phone number in E.164 format').fill(phoneE164);
  await page.getByRole('button', { name: 'Send one-time code' }).click();
  await expect(page.getByText('LOCAL TEST CODE · NOT SMS'), 'the OTP challenge must return a local development code').toBeVisible();
  const code = await page.getByText(/^\d{6}$/).innerText();
  await page.getByLabel('Six-digit sign-in code').fill(code);
  await page.getByRole('button', { name: 'Verify and continue' }).click();

  await expect(page.getByText('Your account')).toBeVisible();
  const displayName = `E2E ${testInfo.project.name}`;
  await page.getByLabel('Display name').fill(displayName);
  const profileUpdate = page.waitForResponse((response) =>
    response.url().endsWith('/api/v1/me') && response.request().method() === 'PUT',
  );
  await page.getByRole('button', { name: 'Save profile' }).click();
  const savedProfile = await profileUpdate;
  expect(savedProfile.ok()).toBe(true);
  expect((await savedProfile.json()).displayName).toBe(displayName);

  await page.getByRole('button', { name: 'Add vehicle' }).click();
  await page.getByRole('button', { name: 'JSW MG Motor India' }).click();
  await page.getByRole('button', { name: /Comet EV/ }).click();
  await page.getByRole('button', { name: 'Executive' }).click();
  await page.getByRole('button', { name: /2024/ }).click();
  await expect(page.getByText('2024 Comet EV')).toBeVisible();
  await page.screenshot({ path: testInfo.outputPath('driver-garage.png'), fullPage: true });

  await page.getByRole('tablist', { name: 'Primary navigation' }).getByRole('button', { name: 'Explore' }).click();
  await expect(page.getByLabel('Latitude')).toBeVisible();
  await page.getByLabel('Latitude').fill('17.3850');
  await page.getByLabel('Longitude').fill('78.4867');
  await page.getByRole('button', { name: 'Search chargers' }).click();
  await expect(page.getByText('No scheduled chargers found')).toBeVisible();
  await expect(page.getByText('0 scheduled options')).toBeVisible();
  await page.screenshot({ path: testInfo.outputPath('driver-discovery-empty.png'), fullPage: true });

  expect(browserMessages, browserMessages.join('\n')).toEqual([]);
});

test('host dashboard validates a listing without claiming an unverified physical charger', async ({ page }, testInfo) => {
  const browserMessages: string[] = [];
  page.on('pageerror', (error) => browserMessages.push(error.message));
  page.on('console', (message) => {
    if (message.type() === 'error' || message.type() === 'warning') browserMessages.push(`${message.type()}: ${message.text()}`);
  });

  await page.goto('/account');
  const phoneE164 = `+9199${String(Date.now()).slice(-8).padStart(8, '0')}`;
  await page.getByLabel('Phone number in E.164 format').fill(phoneE164);
  await page.getByRole('button', { name: 'Send one-time code' }).click();
  await expect(page.getByText('LOCAL TEST CODE · NOT SMS')).toBeVisible();
  const code = await page.getByText(/^\d{6}$/).innerText();
  await page.getByLabel('Six-digit sign-in code').fill(code);
  await page.getByRole('button', { name: 'Verify and continue' }).click();
  await expect(page.getByText('Your account')).toBeVisible();

  await page.getByRole('tablist', { name: 'Primary navigation' }).getByRole('button', { name: 'Host' }).click();
  await expect(page.getByText('Tell us about your charger')).toBeVisible();
  await page.getByLabel('Listing name').fill('E2E unverified test listing');
  await page.getByLabel('Manual charger details or label text (if not listed)').fill('Synthetic test only; no physical charger');
  await page.getByLabel('Exact address (private)').fill('Local test address');
  await page.getByLabel('Latitude').fill('17.3850');
  await page.getByLabel('Longitude').fill('78.4867');
  await page.getByLabel('Price per hour (₹)').fill('10');

  let listingPosts = 0;
  page.on('request', (request) => {
    if (request.method() === 'POST' && request.url().endsWith('/api/v1/me/listings')) listingPosts += 1;
  });
  await page.getByRole('button', { name: 'Submit for review' }).click();
  await expect(page.getByText('Complete each field and confirm the charger and safety acknowledgement.')).toBeVisible();
  expect(listingPosts, 'the UI must not submit an unverified physical charger claim').toBe(0);
  await expect(page.getByText('Payments are simulated')).toBeVisible();
  await page.screenshot({ path: testInfo.outputPath('host-listing-validation.png'), fullPage: true });

  expect(browserMessages, browserMessages.join('\n')).toEqual([]);
});

test('driver can save an unlisted vehicle with its own charging details', async ({ page }, testInfo) => {
  const browserMessages: string[] = [];
  page.on('pageerror', (error) => browserMessages.push(error.message));
  page.on('console', (message) => {
    if (message.type() === 'error' || message.type() === 'warning') browserMessages.push(`${message.type()}: ${message.text()}`);
  });

  await page.goto('/account');
  const phoneE164 = `+9199${String(Date.now()).slice(-8).padStart(8, '0')}`;
  await page.getByLabel('Phone number in E.164 format').fill(phoneE164);
  await page.getByRole('button', { name: 'Send one-time code' }).click();
  await expect(page.getByText('LOCAL TEST CODE · NOT SMS')).toBeVisible();
  const code = await page.getByText(/^\d{6}$/).innerText();
  await page.getByLabel('Six-digit sign-in code').fill(code);
  await page.getByRole('button', { name: 'Verify and continue' }).click();
  await expect(page.getByText('Your account')).toBeVisible();

  await page.getByRole('button', { name: 'Add vehicle' }).click();
  await page.getByRole('button', { name: 'Enter vehicle details' }).click();
  await page.getByLabel('Vehicle company').fill(`E2E Motors ${testInfo.project.name}`);
  await page.getByLabel('Vehicle model').fill('Manual Charge Test');
  await page.getByRole('radio', { name: '4 wheeler' }).click();
  await page.getByLabel('Charging connector type').fill('CCS2');
  await page.getByLabel('Maximum AC charging kilowatts').fill('7.4');
  await page.getByLabel('Maximum DC charging kilowatts').fill('50');
  await page.getByLabel('Other charging details').fill('Synthetic test details; not verified');
  await page.screenshot({ path: testInfo.outputPath('manual-vehicle-entry.png'), fullPage: true });
  await page.getByRole('button', { name: 'Save vehicle details' }).click();

  await expect(page.getByText(/four wheeler · manual details · not verified/)).toBeVisible();
  await expect(page.getByText('CCS2 · AC 7.4 kW · DC 50 kW')).toBeVisible();
  await page.getByRole('tablist', { name: 'Primary navigation' }).getByRole('button', { name: 'Explore' }).click();
  await expect(page.getByText('Add a verified catalogue vehicle')).toBeVisible();
  expect(browserMessages, browserMessages.join('\n')).toEqual([]);
});

async function capture(page: import('@playwright/test').Page, testInfo: import('@playwright/test').TestInfo, screen: string) {
  const overflows = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
  expect(overflows, `${screen} overflows the viewport horizontally`).toBe(false);
  await expect(page).toHaveScreenshot(`${screen}.png`, { fullPage: true, animations: 'disabled' });
  await page.screenshot({ path: testInfo.outputPath(`${screen}.png`), fullPage: true });
}
