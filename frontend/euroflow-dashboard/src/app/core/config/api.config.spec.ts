import { TestBed } from '@angular/core/testing';

import { API_CONFIGURATION } from './api.config';

describe('API_CONFIGURATION', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({});
  });

  it('should configure the orders endpoint', () => {
    const configuration =
      TestBed.inject(API_CONFIGURATION);

    expect(configuration.orders).toBe('/api/v1/orders');
  });

  it('should configure the inventory endpoint', () => {
    const configuration =
      TestBed.inject(API_CONFIGURATION);

    expect(configuration.inventory).toBe(
      '/api/v1/inventory',
    );
  });

  it('should configure the shipments endpoint', () => {
    const configuration =
      TestBed.inject(API_CONFIGURATION);

    expect(configuration.shipments).toBe(
      '/api/v1/shipments',
    );
  });

  it('should use relative same-origin API endpoints', () => {
    const configuration =
      TestBed.inject(API_CONFIGURATION);

    for (const endpoint of Object.values(configuration)) {
      expect(endpoint.startsWith('/api/')).toBe(true);
    }
  });
});
