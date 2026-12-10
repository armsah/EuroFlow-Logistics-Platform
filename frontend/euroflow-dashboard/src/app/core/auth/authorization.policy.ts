import {
  Permission,
  Permissions,
  Roles,
  Role
} from './auth.permissions';

const permissionRoles:
  Readonly<Record<Permission, readonly Role[]>> = {
    [Permissions.OrdersRead]: [
      Roles.OrdersRead,
      Roles.OrdersAdmin
    ],
    [Permissions.OrdersWrite]: [
      Roles.OrdersWrite,
      Roles.OrdersAdmin
    ],
    [Permissions.InventoryRead]: [
      Roles.InventoryRead,
      Roles.InventoryAdmin
    ],
    [Permissions.InventoryWrite]: [
      Roles.InventoryWrite,
      Roles.InventoryAdmin
    ],
    [Permissions.ShipmentsRead]: [
      Roles.ShipmentsRead,
      Roles.ShipmentsAdmin
    ],
    [Permissions.ShipmentsWrite]: [
      Roles.ShipmentsWrite,
      Roles.ShipmentsAdmin
    ]
  };

export function hasPermission(
  permission: Permission,
  roles: readonly string[],
  scopes: readonly string[]
): boolean {
  return scopes.includes(permission) ||
    permissionRoles[permission].some(
      role => roles.includes(role)
    );
}
