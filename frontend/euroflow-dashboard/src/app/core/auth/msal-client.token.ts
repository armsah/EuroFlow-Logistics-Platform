import { inject, InjectionToken } from '@angular/core';

import {
  BrowserCacheLocation,
  IPublicClientApplication,
  PublicClientApplication
} from '@azure/msal-browser';

import { AUTH_CONFIGURATION } from './auth.config';

export const MSAL_CLIENT =
  new InjectionToken<IPublicClientApplication>('MSAL_CLIENT', {
    providedIn: 'root',
    factory: () => {
      const config = inject(AUTH_CONFIGURATION);

      return new PublicClientApplication({
        auth: {
          clientId: config.clientId,
          authority:
            `https://login.microsoftonline.com/${config.tenantId}`,
          redirectUri: window.location.origin,
          postLogoutRedirectUri: window.location.origin
        },
        cache: {
          cacheLocation: BrowserCacheLocation.SessionStorage
        }
      });
    }
  });
