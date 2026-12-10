import { TestBed } from '@angular/core/testing';

import {
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import { AuthService } from './auth.service';
import { AUTH_CONFIGURATION } from './auth.config';
import { Permissions } from './auth.permissions';

const msal = vi.hoisted(() => ({
  initialize: vi.fn(),
  handleRedirectPromise: vi.fn(),
  getAllAccounts: vi.fn(),
  getActiveAccount: vi.fn(),
  setActiveAccount: vi.fn(),
  loginRedirect: vi.fn(),
  logoutRedirect: vi.fn(),
  acquireTokenSilent: vi.fn(),
  acquireTokenRedirect: vi.fn()
}));

vi.mock('@azure/msal-browser', () => ({
  BrowserCacheLocation: {
    SessionStorage: 'sessionStorage'
  },
  PublicClientApplication: class {
    initialize = msal.initialize;
    handleRedirectPromise = msal.handleRedirectPromise;
    getAllAccounts = msal.getAllAccounts;
    getActiveAccount = msal.getActiveAccount;
    setActiveAccount = msal.setActiveAccount;
    loginRedirect = msal.loginRedirect;
    logoutRedirect = msal.logoutRedirect;
    acquireTokenSilent = msal.acquireTokenSilent;
    acquireTokenRedirect = msal.acquireTokenRedirect;
  }
}));

describe('MSAL authentication service', () => {
  const configuration = {
    tenantId: '11111111-1111-1111-1111-111111111111',
    clientId: '22222222-2222-2222-2222-222222222222',
    apiClientId: '33333333-3333-3333-3333-333333333333'
  };

  const account = {
    tenantId: configuration.tenantId,
    name: 'EuroFlow User',
    username: 'user@example.com',
    homeAccountId: 'account-id',
    localAccountId: 'local-id',
    environment: 'login.microsoftonline.com'
  };

  let service: AuthService;

  beforeEach(() => {
    vi.resetAllMocks();

    msal.initialize.mockResolvedValue(undefined);
    msal.handleRedirectPromise.mockResolvedValue(null);
    msal.getAllAccounts.mockReturnValue([]);
    msal.getActiveAccount.mockReturnValue(null);
    msal.loginRedirect.mockResolvedValue(undefined);
    msal.logoutRedirect.mockResolvedValue(undefined);
    msal.acquireTokenRedirect.mockResolvedValue(undefined);

    TestBed.configureTestingModule({
      providers: [
        {
          provide: AUTH_CONFIGURATION,
          useValue: configuration
        }
      ]
    });

    service = TestBed.inject(AuthService);
  });

  it('initializes without an authenticated account', async () => {
    await service.initialize();

    expect(service.isAuthenticated()).toBe(false);
  });

  it('initializes MSAL only once', async () => {
    await Promise.all([
      service.initialize(),
      service.initialize(),
      service.initialize()
    ]);

    expect(msal.initialize).toHaveBeenCalledOnce();
  });

  it('restores a cached account', async () => {
    msal.getAllAccounts.mockReturnValue([account]);

    await service.initialize();

    expect(service.isAuthenticated()).toBe(true);
    expect(service.displayName()).toBe('EuroFlow User');
  });

  it('restores the redirect authentication result', async () => {
    msal.handleRedirectPromise.mockResolvedValue({ account });

    await service.initialize();

    expect(service.isAuthenticated()).toBe(true);
  });

  it('rejects accounts from another tenant', async () => {
    msal.getActiveAccount.mockReturnValue({
      ...account,
      tenantId: 'different-tenant'
    });

    await service.initialize();

    expect(service.isAuthenticated()).toBe(false);
  });

  it('does not arbitrarily select multiple cached accounts',
    async () => {
      msal.getAllAccounts.mockReturnValue([
        account,
        { ...account, homeAccountId: 'another-account' }
      ]);

      await service.initialize();

      expect(service.isAuthenticated()).toBe(false);
    }
  );

  it('initiates interactive sign-in', async () => {
    await service.login();

    expect(msal.loginRedirect).toHaveBeenCalledWith(
      expect.objectContaining({
        scopes: ['openid', 'profile'],
        prompt: 'select_account'
      })
    );
  });

  it('rejects token acquisition without authentication',
    async () => {
      await expect(
        service.acquireAccessToken(Permissions.OrdersRead)
      ).rejects.toThrow('Authentication required.');
    }
  );

  it('acquires a scoped API access token', async () => {
    msal.getAllAccounts.mockReturnValue([account]);

    msal.acquireTokenSilent.mockResolvedValue({
      accessToken: 'test-token'
    });

    expect(
      await service.acquireAccessToken(Permissions.OrdersRead)
    ).toBe('test-token');

    expect(msal.acquireTokenSilent).toHaveBeenCalledWith({
      account,
      scopes: [
        `api://${configuration.apiClientId}/Orders.Read.Delegated`
      ]
    });
  });

  it('rejects an empty access token', async () => {
    msal.getAllAccounts.mockReturnValue([account]);

    msal.acquireTokenSilent.mockResolvedValue({
      accessToken: ''
    });

    await expect(
      service.acquireAccessToken(Permissions.OrdersRead)
    ).rejects.toThrow('Access token unavailable.');
  });

  it('requests interactive API permission acquisition',
    async () => {
      msal.getAllAccounts.mockReturnValue([account]);

      await service.requestPermission(Permissions.OrdersWrite);

      expect(msal.acquireTokenRedirect).toHaveBeenCalledWith({
        account,
        scopes: [
          `api://${configuration.apiClientId}/Orders.Write.Delegated`
        ]
      });
    }
  );

  it('initiates logout and clears account state', async () => {
    msal.getAllAccounts.mockReturnValue([account]);

    await service.initialize();
    await service.logout();

    expect(msal.logoutRedirect).toHaveBeenCalledWith({
      account
    });

    expect(service.isAuthenticated()).toBe(false);
  });
});
