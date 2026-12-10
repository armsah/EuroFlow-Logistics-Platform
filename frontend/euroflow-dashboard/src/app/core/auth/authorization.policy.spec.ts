import { describe, expect, it } from 'vitest';

import { hasPermission } from './authorization.policy';

import {
  Permissions,
  Roles,
  qualifyPermission
} from './auth.permissions';

describe('Authorization policy', () => {
  it.each(Object.values(Permissions))(
    'allows delegated scope %s',
    permission => {
      expect(
        hasPermission(permission, [], [permission])
      ).toBe(true);
    }
  );

  it.each([
    [Permissions.OrdersRead, Roles.OrdersRead],
    [Permissions.OrdersWrite, Roles.OrdersWrite],
    [Permissions.OrdersRead, Roles.OrdersAdmin],
    [Permissions.OrdersWrite, Roles.OrdersAdmin],
    [Permissions.InventoryRead, Roles.InventoryAdmin],
    [Permissions.InventoryWrite, Roles.InventoryAdmin],
    [Permissions.ShipmentsRead, Roles.ShipmentsAdmin],
    [Permissions.ShipmentsWrite, Roles.ShipmentsAdmin]
  ] as const)('allows %s with role %s', (permission, role) => {
    expect(hasPermission(permission, [role], [])).toBe(true);
  });

  it.each([
    [Permissions.OrdersWrite, Roles.OrdersRead],
    [Permissions.InventoryWrite, Roles.OrdersAdmin],
    [Permissions.ShipmentsWrite, Roles.InventoryAdmin]
  ] as const)('denies %s with role %s', (permission, role) => {
    expect(hasPermission(permission, [role], [])).toBe(false);
  });

  it.each(Object.values(Permissions))(
    'denies missing permission %s',
    permission => {
      expect(hasPermission(permission, [], [])).toBe(false);
    }
  );

  it('denies unknown roles', () => {
    expect(hasPermission(
      Permissions.OrdersRead,
      ['Administrator'],
      []
    )).toBe(false);
  });

  it('qualifies API permissions', () => {
    expect(qualifyPermission(
      'api-client-id',
      Permissions.OrdersRead
    )).toBe(
      'api://api-client-id/Orders.Read.Delegated'
    );
  });
});
