import { describe, expect, it } from 'vitest';

import { routes } from './app.routes';

import {
  authGuard,
  guestGuard
} from './core/auth/auth.guard';

describe('Application routes', () => {
  const protectedPaths = [
    'dashboard',
    'orders',
    'inventory',
    'shipments'
  ];

  it('redirects root to dashboard', () => {
    expect(routes.find(route => route.path === '')).toMatchObject({
      redirectTo: 'dashboard',
      pathMatch: 'full'
    });
  });

  it.each(protectedPaths)('defines route %s', path => {
    expect(
      routes.find(route => route.path === path)
    ).toBeDefined();
  });

  it.each(protectedPaths)('lazy loads route %s', path => {
    expect(
      routes.find(route => route.path === path)?.loadComponent
    ).toBeTypeOf('function');
  });

  it.each(protectedPaths)('protects route %s', path => {
    expect(
      routes.find(route => route.path === path)?.canActivate
    ).toContain(authGuard);
  });

  it('configures the guest login route', () => {
    expect(
      routes.find(route => route.path === 'login')?.canActivate
    ).toContain(guestGuard);
  });

  it('redirects unknown routes to dashboard', () => {
    expect(
      routes.find(route => route.path === '**')?.redirectTo
    ).toBe('dashboard');
  });
});
