import { Permission, Permissions } from './auth.permissions';

export function resolveApiPermission(
  requestUrl: string,
  method: string,
  origin: string
): Permission | null {
  let url: URL;

  try {
    url = new URL(requestUrl, origin);
  } catch {
    return null;
  }

  if (
    url.origin !== origin ||
    url.username ||
    url.password
  ) {
    return null;
  }

  const path = url.pathname;
  const verb = method.toUpperCase();

  if (/%2f|%5c|%2e/i.test(path)) {
    return null;
  }

  const matches = (base: string): boolean =>
    path === base || path.startsWith(`${base}/`);

  if (matches('/api/v1/orders')) {
    if (verb === 'GET') {
      return Permissions.OrdersRead;
    }

    if (verb === 'POST') {
      return Permissions.OrdersWrite;
    }
  }

  if (matches('/api/v1/inventory')) {
    if (verb === 'GET') {
      return Permissions.InventoryRead;
    }

    if (verb === 'POST') {
      return Permissions.InventoryWrite;
    }
  }

  if (matches('/api/v1/shipments')) {
    if (verb === 'GET') {
      return Permissions.ShipmentsRead;
    }

    if (verb === 'POST') {
      return Permissions.ShipmentsWrite;
    }
  }

  return null;
}
