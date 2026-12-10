import {
  Injectable,
  computed,
  inject,
  signal
} from '@angular/core';

import {
  AccountInfo,
  BrowserCacheLocation,
  PublicClientApplication
} from '@azure/msal-browser';

import { AUTH_CONFIGURATION } from './auth.config';
import { Permission, qualifyPermission } from './auth.permissions';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly config = inject(AUTH_CONFIGURATION);

  private readonly client = new PublicClientApplication({
    auth: {
      clientId: this.config.clientId,
      authority:
        `https://login.microsoftonline.com/${this.config.tenantId}`,
      redirectUri: window.location.origin,
      postLogoutRedirectUri: window.location.origin
    },
    cache: {
      cacheLocation: BrowserCacheLocation.SessionStorage
    }
  });

  private readonly accountState = signal<AccountInfo | null>(null);

  readonly account = this.accountState.asReadonly();

  readonly isAuthenticated = computed(
    () => this.account() !== null
  );

  readonly displayName = computed(
    () => this.account()?.name ??
          this.account()?.username ??
          ''
  );

  private initialization?: Promise<void>;

  initialize(): Promise<void> {
    this.initialization ??= this.initializeClient();
    return this.initialization;
  }

  private async initializeClient(): Promise<void> {
    await this.client.initialize();

    const result = await this.client.handleRedirectPromise();

    const accounts = this.client.getAllAccounts().filter(
      account => account.tenantId.toLowerCase() ===
        this.config.tenantId.toLowerCase()
    );

    const selected =
      result?.account ??
      this.client.getActiveAccount() ??
      (accounts.length === 1 ? accounts[0] : null);

    const account =
      selected?.tenantId.toLowerCase() ===
      this.config.tenantId.toLowerCase()
        ? selected
        : null;

    this.client.setActiveAccount(account);
    this.accountState.set(account);
  }

  async login(): Promise<void> {
    await this.initialize();

    await this.client.loginRedirect({
      scopes: ['openid', 'profile'],
      prompt: 'select_account',
      redirectStartPage: `${window.location.origin}/dashboard`
    });
  }

  async logout(): Promise<void> {
    await this.initialize();

    const account = this.account();

    await this.client.logoutRedirect({
      account: account ?? undefined
    });

    this.accountState.set(null);
    this.client.setActiveAccount(null);
  }

  async acquireAccessToken(
    permission: Permission
  ): Promise<string> {
    await this.initialize();

    const account = this.account();

    if (!account) {
      throw new Error('Authentication required.');
    }

    const result = await this.client.acquireTokenSilent({
      account,
      scopes: [
        qualifyPermission(this.config.apiClientId, permission)
      ]
    });

    if (!result.accessToken) {
      throw new Error('Access token unavailable.');
    }

    return result.accessToken;
  }

  async requestPermission(
    permission: Permission
  ): Promise<void> {
    await this.initialize();

    const account = this.account();

    if (!account) {
      throw new Error('Authentication required.');
    }

    await this.client.acquireTokenRedirect({
      account,
      scopes: [
        qualifyPermission(this.config.apiClientId, permission)
      ]
    });
  }
}
