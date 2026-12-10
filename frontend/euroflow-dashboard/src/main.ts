import { bootstrapApplication } from '@angular/platform-browser';

import { appConfig } from './app/app.config';
import { App } from './app/app';

import {
  AUTH_CONFIGURATION,
  loadAuthConfiguration
} from './app/core/auth/auth.config';

async function bootstrap(): Promise<void> {
  const configuration = await loadAuthConfiguration();

  await bootstrapApplication(App, {
    providers: [
      ...appConfig.providers,
      {
        provide: AUTH_CONFIGURATION,
        useValue: configuration
      }
    ]
  });
}

bootstrap().catch(() => {
  const root = document.querySelector('app-root');

  if (root) {
    root.textContent =
      'EuroFlow could not initialize. Check authentication configuration.';
  }
});
