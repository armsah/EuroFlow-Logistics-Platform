import { TestBed } from '@angular/core/testing';

import {
  ActivatedRouteSnapshot,
  provideRouter,
  Router,
  RouterStateSnapshot,
  UrlTree
} from '@angular/router';

import {
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import { authGuard, guestGuard } from './auth.guard';
import { AuthService } from './auth.service';

describe('Authentication guards', () => {
  const auth = {
    initialize: vi.fn().mockResolvedValue(undefined),
    isAuthenticated: vi.fn()
  };

  beforeEach(() => {
    vi.clearAllMocks();

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: auth
        }
      ]
    });
  });

  async function executeGuard(guard = authGuard) {
    return TestBed.runInInjectionContext(() =>
      guard(
        {} as ActivatedRouteSnapshot,
        {} as RouterStateSnapshot
      )
    );
  }

  it('allows authenticated users', async () => {
    auth.isAuthenticated.mockReturnValue(true);
    expect(await executeGuard()).toBe(true);
  });

  it('redirects unauthenticated users to login', async () => {
    auth.isAuthenticated.mockReturnValue(false);

    const result = await executeGuard();

    expect(result).toBeInstanceOf(UrlTree);

    expect(
      TestBed.inject(Router).serializeUrl(result as UrlTree)
    ).toBe('/login');
  });

  it('initializes authentication before authorization', async () => {
    auth.isAuthenticated.mockReturnValue(true);

    await executeGuard();

    expect(auth.initialize).toHaveBeenCalledOnce();
  });

  it('allows unauthenticated users to access login', async () => {
    auth.isAuthenticated.mockReturnValue(false);

    expect(await executeGuard(guestGuard)).toBe(true);
  });

  it('redirects authenticated users away from login', async () => {
    auth.isAuthenticated.mockReturnValue(true);

    const result = await executeGuard(guestGuard);

    expect(
      TestBed.inject(Router).serializeUrl(result as UrlTree)
    ).toBe('/dashboard');
  });
});
