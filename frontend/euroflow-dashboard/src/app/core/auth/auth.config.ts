import { InjectionToken } from '@angular/core';

export interface AuthConfiguration {
  readonly tenantId: string;
  readonly clientId: string;
  readonly apiClientId: string;
}

export const AUTH_CONFIGURATION =
  new InjectionToken<AuthConfiguration>('AUTH_CONFIGURATION');

const uuidPattern =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isValidAuthConfiguration(
  value: unknown
): value is AuthConfiguration {
  if (typeof value !== 'object' || value === null) {
    return false;
  }

  const config = value as Record<string, unknown>;

  return ['tenantId', 'clientId', 'apiClientId'].every(
    key =>
      typeof config[key] === 'string' &&
      uuidPattern.test(config[key] as string)
  );
}

export async function loadAuthConfiguration():
  Promise<AuthConfiguration> {
  const response = await fetch('/auth-config.json', {
    cache: 'no-store',
    credentials: 'same-origin'
  });

  if (!response.ok) {
    throw new Error('Authentication configuration could not be loaded.');
  }

  const configuration: unknown = await response.json();

  if (!isValidAuthConfiguration(configuration)) {
    throw new Error('Invalid authentication configuration.');
  }

  return configuration;
}
