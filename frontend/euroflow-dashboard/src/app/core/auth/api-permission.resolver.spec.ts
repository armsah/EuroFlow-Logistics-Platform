import { describe, expect, it } from 'vitest';

import {
  resolveApiPermission
} from './api-permission.resolver';

import { Permissions } from './auth.permissions';

describe('API permission resolver', () => {
  const origin = 'http://localhost:4200';

  it.each([
    ['/api/v1/orders', 'GET', Permissions.OrdersRead],
    ['/api/v1/orders', 'POST', Permissions.OrdersWrite],
    ['/api/v1/orders/123', 'GET', Permissions.OrdersRead],
    ['/api/v1/inventory', 'GET', Permissions.InventoryRead],
    ['/api/v1/inventory', 'POST', Permissions.InventoryWrite],
    ['/api/v1/inventory/replenishments', 'POST',
      Permissions.InventoryWrite],
    ['/api/v1/shipments', 'GET', Permissions.ShipmentsRead],
    ['/api/v1/shipments/123/actions', 'POST',
      Permissions.ShipmentsWrite],
    ['/api/v1/shipments/tracking?trackingNumber=EF123',
      'GET', Permissions.ShipmentsRead]
  ])('resolves %s %s', (url, method, permission) => {
    expect(
      resolveApiPermission(url, method, origin)
    ).toBe(permission);
  });

  it.each([
    'https://external.example/api/v1/orders',
    '//external.example/api/v1/orders',
    'http://localhost:8081/api/v1/orders',
    '/api/v1/orders-malicious',
    '/auth-config.json',
    '/assets/logo.svg',
    '/actuator/health',
    '/api/v1/unknown',
    '/api/v1/orders/%2fexternal',
    '/api/v1/orders/%5cexternal'
  ])('rejects unauthorized destination %s', url => {
    expect(
      resolveApiPermission(url, 'GET', origin)
    ).toBeNull();
  });

  it.each(['DELETE', 'PATCH', 'PUT'])(
    'rejects unsupported method %s',
    method => {
      expect(
        resolveApiPermission('/api/v1/orders', method, origin)
      ).toBeNull();
    }
  );

  it('accepts same-origin absolute API URLs', () => {
    expect(
      resolveApiPermission(
        `${origin}/api/v1/orders`,
        'GET',
        origin
      )
    ).toBe(Permissions.OrdersRead);
  });
});
