export const Permissions = {
  OrdersRead: 'Orders.Read.Delegated',
  OrdersWrite: 'Orders.Write.Delegated',
  InventoryRead: 'Inventory.Read.Delegated',
  InventoryWrite: 'Inventory.Write.Delegated',
  ShipmentsRead: 'Shipments.Read.Delegated',
  ShipmentsWrite: 'Shipments.Write.Delegated'
} as const;

export type Permission =
  typeof Permissions[keyof typeof Permissions];

export const Roles = {
  OrdersRead: 'Orders.Read',
  OrdersWrite: 'Orders.Write',
  OrdersAdmin: 'Orders.Admin',
  InventoryRead: 'Inventory.Read',
  InventoryWrite: 'Inventory.Write',
  InventoryAdmin: 'Inventory.Admin',
  ShipmentsRead: 'Shipments.Read',
  ShipmentsWrite: 'Shipments.Write',
  ShipmentsAdmin: 'Shipments.Admin'
} as const;

export type Role = typeof Roles[keyof typeof Roles];

export function qualifyPermission(
  apiClientId: string,
  permission: Permission
): string {
  return `api://${apiClientId}/${permission}`;
}
