import { expect, test } from '@playwright/test';

const endpoints = [
  '/api/v1/orders',
  '/api/v1/inventory',
  '/api/v1/shipments',
];

test.describe('Gateway and API security', () => {
  for (const endpoint of endpoints) {
    test(`${endpoint} rejects anonymous access`, async ({ request }) => {
      const response = await request.get(endpoint);

      expect(response.status()).toBe(401);
    });

    test(`${endpoint} rejects invalid bearer tokens`, async ({ request }) => {
      const response = await request.get(endpoint, {
        headers: {
          Authorization: 'Bearer invalid-e2e-token',
        },
      });

      expect(response.status()).toBe(401);
    });

    test(`${endpoint} rejects unauthenticated writes`, async ({ request }) => {
      const response = await request.post(endpoint, {
        data: {},
      });

      expect(response.status()).toBe(401);
    });

    test(`${endpoint} rejects forged tenant headers`, async ({ request }) => {
      const response = await request.get(endpoint, {
        headers: {
          'X-Tenant-Id': '00000000-0000-0000-0000-000000000001',
        },
      });

      expect(response.status()).toBe(401);
    });
  }

  test('gateway rejects unknown API routes', async ({ request }) => {
    const response = await request.get('/api/v1/unknown-resource');

    expect(response.status()).toBe(404);
  });

  test('dashboard health endpoint is operational', async ({ request }) => {
    const response = await request.get('/healthz');

    expect(response.status()).toBe(200);
    expect(await response.text()).toMatch(/UP/i);
  });
});
