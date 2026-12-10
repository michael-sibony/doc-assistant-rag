import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient, withFetch } from '@angular/common/http';
import { DEMO_MODE } from './app.mode';
import { ApiClient } from './core/api-client';
import { HttpApiClient } from './core/http-api-client';
import { DemoApiClient } from './demo/demo-api-client';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(withFetch()),
    { provide: ApiClient, useClass: DEMO_MODE ? DemoApiClient : HttpApiClient },
  ],
};
