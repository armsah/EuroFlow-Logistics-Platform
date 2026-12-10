import { TestBed } from '@angular/core/testing';

import {
  HttpClient,
  provideHttpClient,
  withInterceptors
} from '@angular/common/http';

import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';

import { firstValueFrom } from 'rxjs';

import {
  afterEach,
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import { AuthService } from '../auth/auth.service';
import { Permissions } from '../auth/auth.permissions';
import { authInterceptor } from './auth.interceptor';

describe('JWT HTTP interceptor', () => {
  const auth = {
    acquireAccessToken: vi.fn()
  };

  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    vi.resetAllMocks();

    auth.acquireAccessToken.mockResolvedValue(
      'test-access-token'
    );

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(
          withInterceptors([authInterceptor])
        ),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: auth
        }
      ]
    });

    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it.each([
    ['/api/v1/orders', Permissions.OrdersRead],
    ['/api/v1/inventory', Permissions.InventoryRead],
    ['/api/v1/shipments', Permissions.ShipmentsRead]
  ])('attaches a scoped token to %s', async (url, permission) => {
    const response = firstValueFrom(http.get(url));

    await Promise.resolve();

    const request = controller.expectOne(url);

    expect(
      request.request.headers.get('Authorization')
    ).toBe('Bearer test-access-token');

    expect(auth.acquireAccessToken).toHaveBeenCalledWith(
      permission
    );

    request.flush([]);

    await response;
  });

  it('requests a write scope for inventory creation', async () => {
    const response = firstValueFrom(
      http.post('/api/v1/inventory', {})
    );

    await Promise.resolve();

    const request = controller.expectOne('/api/v1/inventory');

    expect(auth.acquireAccessToken).toHaveBeenCalledWith(
      Permissions.InventoryWrite
    );

    request.flush({});

    await response;
  });

  it.each([
    'https://external.example/api/v1/orders',
    '/auth-config.json',
    '/assets/logo.svg',
    '/actuator/health'
  ])('does not disclose tokens to %s', async url => {
    const response = firstValueFrom(http.get(url));

    const request = controller.expectOne(url);

    expect(
      request.request.headers.has('Authorization')
    ).toBe(false);

    expect(auth.acquireAccessToken).not.toHaveBeenCalled();

    request.flush({});

    await response;
  });

  it('does not send requests when token acquisition fails',
    async () => {
      auth.acquireAccessToken.mockRejectedValue(
        new Error('Authentication required.')
      );

      await expect(
        firstValueFrom(http.get('/api/v1/orders'))
      ).rejects.toThrow('Authentication required.');

      controller.expectNone('/api/v1/orders');
    }
  );
});
