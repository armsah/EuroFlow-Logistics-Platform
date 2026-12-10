import { expect, test } from '@playwright/test';

test.describe('EuroFlow dashboard', () => {
  test('dashboard serves the application shell', async ({ page }) => {
    const response = await page.goto('/');

    expect(response).not.toBeNull();
    expect(response?.status()).toBe(200);

    await expect(page.locator('body')).toBeVisible();
    await expect(page).toHaveTitle(/EuroFlow/i);
  });

  test('unauthenticated users receive a login interface', async ({ page }) => {
    await page.goto('/');

    const login = page.getByRole('button', {
      name: /sign in|log in|login/i,
    });

    await expect(login.first()).toBeVisible();
  });

  test('dashboard loads without uncaught JavaScript errors', async ({ page }) => {
    const errors: string[] = [];

    page.on('pageerror', (error) => {
      errors.push(error.message);
    });

    await page.goto('/');
    await page.waitForLoadState('load');

    await expect(page.locator('body')).toBeVisible();

    expect(errors).toEqual([]);
  });

  test('runtime authentication configuration is available', async ({ request }) => {
    const response = await request.get('/auth-config.json');

    expect(response.status()).toBe(200);

    const configuration = await response.json();

    const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

    expect(configuration.tenantId).toMatch(uuid);
    expect(configuration.clientId).toMatch(uuid);
    expect(configuration.apiClientId).toMatch(uuid);

    expect(configuration.clientSecret).toBeUndefined();
    expect(configuration.password).toBeUndefined();
  });

  test('dashboard supports a mobile viewport', async ({ page }) => {
    await page.setViewportSize({
      width: 390,
      height: 844,
    });

    await page.goto('/');

    await expect(page.locator('body')).toBeVisible();

    const dimensions = await page.evaluate(() => ({
      viewport: window.innerWidth,
      document: document.documentElement.scrollWidth,
    }));

    expect(dimensions.document).toBeLessThanOrEqual(
      dimensions.viewport + 1,
    );
  });

  test('dashboard remains available after browser refresh', async ({ page }) => {
    await page.goto('/');

    const response = await page.reload();

    expect(response?.status()).toBe(200);
    await expect(page.locator('body')).toBeVisible();
  });
});
