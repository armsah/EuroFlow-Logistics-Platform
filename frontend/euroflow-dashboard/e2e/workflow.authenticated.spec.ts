import {
  expect,
  test,
  type APIRequestContext,
} from '@playwright/test';

import { randomUUID } from 'node:crypto';

const token = process.env['E2E_ACCESS_TOKEN'];

interface InventoryItem {
  id: string;
  sku: string;
  totalQuantity: number;
  reservedQuantity: number;
  availableQuantity: number;
}

interface Order {
  id: string;
  status: string;
}

interface Shipment {
  id: string;
  orderId: string;
  status: string;
}

function headers(): Record<string, string> {
  if (!token) {
    throw new Error('E2E_ACCESS_TOKEN is required');
  }

  return {
    Authorization: `Bearer ${token}`,
    'Content-Type': 'application/json',
  };
}

async function getResource<T>(
  request: APIRequestContext,
  path: string,
): Promise<T> {
  const response = await request.get(path, {
    headers: headers(),
  });

  expect(response.status()).toBe(200);

  return await response.json() as T;
}

async function postResource<T>(
  request: APIRequestContext,
  path: string,
  data: object,
): Promise<T> {
  const response = await request.post(path, {
    headers: headers(),
    data,
  });

  expect(response.ok(), `POST ${path} failed: HTTP ${response.status()}`).toBeTruthy();

  return await response.json() as T;
}

async function waitForShipment(
  request: APIRequestContext,
  orderId: string,
): Promise<Shipment> {
  let shipment: Shipment | undefined;

  await expect.poll(
    async () => {
      const response = await request.get(
        `/api/v1/shipments/orders/${orderId}`,
        { headers: headers() },
      );

      if (response.status() === 404) {
        return false;
      }

      expect(response.status()).toBe(200);

      shipment = await response.json() as Shipment;

      return shipment?.orderId === orderId;
    },
    {
      timeout: 90_000,
      intervals: [1_000, 2_000, 5_000],
    },
  ).toBe(true);

  if (!shipment) {
    throw new Error('Shipment was not created');
  }

  return shipment;
}

async function shipmentAction(
  request: APIRequestContext,
  shipmentId: string,
  action: string,
  expectedStatus: string,
): Promise<void> {
  await postResource(
    request,
    `/api/v1/shipments/${shipmentId}/actions`,
    { action },
  );

  await expect.poll(async () => {
    const shipment = await getResource<Shipment>(
      request,
      `/api/v1/shipments/${shipmentId}`,
    );

    return shipment.status;
  }).toBe(expectedStatus);
}

test.describe('Authenticated logistics workflow', () => {
  test.skip(!token, 'A valid Entra access token is required');

  test('authorized user can read all three services', async ({ request }) => {
    for (const endpoint of [
      '/api/v1/orders',
      '/api/v1/inventory',
      '/api/v1/shipments',
    ]) {
      const response = await request.get(endpoint, {
        headers: headers(),
      });

      expect(response.status()).toBe(200);
    }
  });

  test('inventory reservation and shipment delivery complete an order', async ({
    request,
  }) => {
    test.setTimeout(180_000);

    const sku = `E2E-${randomUUID().slice(0, 12).toUpperCase()}`;

    const inventory = await postResource<InventoryItem>(
      request,
      '/api/v1/inventory',
      {
        sku,
        initialQuantity: 100,
      },
    );

    expect(inventory.totalQuantity).toBe(100);
    expect(inventory.availableQuantity).toBe(100);

    const order = await postResource<Order>(
      request,
      '/api/v1/orders',
      {
        customerReference: sku,
        sku,
        quantity: 5,
      },
    );

    expect(order.id).toBeTruthy();

    const shipment = await waitForShipment(request, order.id);

    expect(shipment.status).toBe('CREATED');

    await expect.poll(async () => {
      const item = await getResource<InventoryItem>(
        request,
        `/api/v1/inventory/${inventory.id}`,
      );

      return item.reservedQuantity;
    }, {
      timeout: 60_000,
    }).toBe(5);

    await shipmentAction(
      request, shipment.id, 'PREPARE', 'READY_FOR_DISPATCH',
    );

    await shipmentAction(
      request, shipment.id, 'DISPATCH', 'IN_TRANSIT',
    );

    await shipmentAction(
      request, shipment.id, 'OUT_FOR_DELIVERY', 'OUT_FOR_DELIVERY',
    );

    await shipmentAction(
      request, shipment.id, 'DELIVER', 'DELIVERED',
    );

    await expect.poll(async () => {
      const current = await getResource<Order>(
        request,
        `/api/v1/orders/${order.id}`,
      );

      return current.status;
    }, {
      timeout: 60_000,
    }).toBe('DELIVERED');

    await expect.poll(async () => {
      const item = await getResource<InventoryItem>(
        request,
        `/api/v1/inventory/${inventory.id}`,
      );

      return {
        total: item.totalQuantity,
        reserved: item.reservedQuantity,
        available: item.availableQuantity,
      };
    }, {
      timeout: 60_000,
    }).toEqual({
      total: 95,
      reserved: 0,
      available: 95,
    });
  });
});
