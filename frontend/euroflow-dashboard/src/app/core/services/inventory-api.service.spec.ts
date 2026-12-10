import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';

import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';

import {
  afterEach,
  beforeEach,
  describe,
  expect,
  it
} from 'vitest';

import { InventoryApiService } from './inventory-api.service';
import { API_CONFIGURATION } from '../config/api.config';
import { InventoryItem } from '../models/inventory.model';

describe('InventoryApiService', () => {
  let service: InventoryApiService;
  let http: HttpTestingController;

  const endpoint = '/api/v1/inventory';

  const item: InventoryItem = {
    id: 'inventory-001',
    sku: 'SKU-001',
    totalQuantity: 100,
    reservedQuantity: 25,
    availableQuantity: 75,
    createdAt: '2026-01-01T10:00:00Z',
    version: 0
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: API_CONFIGURATION,
          useValue: {
            orders: '/api/v1/orders',
            inventory: endpoint,
            shipments: '/api/v1/shipments'
          }
        }
      ]
    });

    service = TestBed.inject(InventoryApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('retrieves inventory items', () => {
    service.getItems().subscribe(result => {
      expect(result).toEqual([item]);
    });

    const request = http.expectOne(endpoint);

    expect(request.request.method).toBe('GET');

    request.flush([item]);
  });

  it('retrieves inventory by ID', () => {
    service.getItem(item.id).subscribe(result => {
      expect(result).toEqual(item);
    });

    const request = http.expectOne(`${endpoint}/${item.id}`);

    expect(request.request.method).toBe('GET');

    request.flush(item);
  });

  it('encodes inventory identifiers', () => {
    service.getItem('a/b').subscribe();

    http.expectOne(`${endpoint}/a%2Fb`).flush(item);
  });

  it('creates inventory using a typed request', () => {
    const payload = {
      sku: 'SKU-001',
      initialQuantity: 100
    };

    service.createItem(payload).subscribe(result => {
      expect(result).toEqual(item);
    });

    const request = http.expectOne(endpoint);

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(payload);

    request.flush(item, {
      status: 201,
      statusText: 'Created'
    });
  });

  it('replenishes stock', () => {
    const payload = {
      sku: 'SKU-001',
      quantity: 50
    };

    const updated = {
      ...item,
      totalQuantity: 150,
      availableQuantity: 125,
      version: 1
    };

    service.replenish(payload).subscribe(result => {
      expect(result).toEqual(updated);
    });

    const request = http.expectOne(
      `${endpoint}/replenishments`
    );

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(payload);

    request.flush(updated);
  });

  it('does not send a client-controlled tenant header', () => {
    service.getItems().subscribe();

    const request = http.expectOne(endpoint);

    expect(
      request.request.headers.has('X-Tenant-Id')
    ).toBe(false);

    request.flush([]);
  });

  it('propagates authentication failures', () => {
    service.getItems().subscribe({
      error: error => expect(error.status).toBe(401)
    });

    http.expectOne(endpoint).flush({}, {
      status: 401,
      statusText: 'Unauthorized'
    });
  });

  it('propagates authorization failures', () => {
    service.getItems().subscribe({
      error: error => expect(error.status).toBe(403)
    });

    http.expectOne(endpoint).flush({}, {
      status: 403,
      statusText: 'Forbidden'
    });
  });

  it('propagates duplicate SKU conflicts', () => {
    service.createItem({
      sku: 'SKU-001',
      initialQuantity: 10
    }).subscribe({
      error: error => expect(error.status).toBe(409)
    });

    http.expectOne(endpoint).flush({}, {
      status: 409,
      statusText: 'Conflict'
    });
  });

  it('propagates missing SKU errors', () => {
    service.replenish({
      sku: 'MISSING',
      quantity: 10
    }).subscribe({
      error: error => expect(error.status).toBe(404)
    });

    http.expectOne(`${endpoint}/replenishments`).flush({}, {
      status: 404,
      statusText: 'Not Found'
    });
  });

  it('propagates replenishment conflicts', () => {
    service.replenish({
      sku: 'SKU-001',
      quantity: 10
    }).subscribe({
      error: error => expect(error.status).toBe(409)
    });

    http.expectOne(`${endpoint}/replenishments`).flush({}, {
      status: 409,
      statusText: 'Conflict'
    });
  });
});
