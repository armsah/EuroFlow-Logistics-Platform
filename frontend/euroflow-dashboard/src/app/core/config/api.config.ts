import { InjectionToken } from '@angular/core';

import { environment } from '../../../environments/environment';

export interface ApiConfiguration {
  readonly orders: string;
  readonly inventory: string;
  readonly shipments: string;
}

export const API_CONFIGURATION =
  new InjectionToken<ApiConfiguration>(
    'EuroFlow API Configuration',
    {
      providedIn: 'root',
      factory: () => environment.api,
    },
  );
