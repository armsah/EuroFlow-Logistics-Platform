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

import { OrderApiService } from './order-api.service';
import { API_CONFIGURATION } from '../config/api.config';
import { Order } from '../models/order.model';

describe('OrderApiService', () => {
  let service: OrderApiService;
  let http: HttpTestingController;

  const endpoint = '/api/v1/orders';

  const order: Order = {
    id: 'order-001',
    customerReference: 'CUSTOMER-001',
    sku: 'SKU-001',
    quantity: 5,
    status: 'CREATED',
    createdAt: '2026-01-01T10:00:00Z'
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: API_CONFIGURATION,
          useValue: {
            orders: endpoint,
            inventory: '/api/v1/inventory',
            shipments: '/api/v1/shipments'
          }
        }
      ]
    });

    service = TestBed.inject(OrderApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('retrieves all orders', () => {
    service.getOrders().subscribe(result => {
      expect(result).toEqual([order]);
    });

    const request = http.expectOne(endpoint);

    expect(request.request.method).toBe('GET');

    request.flush([order]);
  });

  it('retrieves an order by ID', () => {
    service.getOrder(order.id).subscribe(result => {
      expect(result).toEqual(order);
    });

    const request = http.expectOne(`${endpoint}/${order.id}`);

    expect(request.request.method).toBe('GET');

    request.flush(order);
  });

  it('encodes order identifiers', () => {
    service.getOrder('a/b').subscribe();

    http.expectOne(`${endpoint}/a%2Fb`).flush(order);
  });

  it('creates an order using the typed request', () => {
    const payload = {
      customerReference: 'CUSTOMER-001',
      sku: 'SKU-001',
      quantity: 5
    };

    service.createOrder(payload).subscribe(result => {
      expect(result).toEqual(order);
    });

    const request = http.expectOne(endpoint);

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(payload);

    request.flush(order, {
      status: 201,
      statusText: 'Created'
    });
  });

  it('does not send a client-controlled tenant header', () => {
    service.getOrders().subscribe();

    const request = http.expectOne(endpoint);

    expect(
      request.request.headers.has('X-Tenant-Id')
    ).toBe(false);

    request.flush([]);
  });

  it('propagates authorization failures', () => {
    service.getOrders().subscribe({
      error: error => expect(error.status).toBe(403)
    });

    http.expectOne(endpoint).flush({}, {
      status: 403,
      statusText: 'Forbidden'
    });
  });

  it('propagates missing-order responses', () => {
    service.getOrder('missing').subscribe({
      error: error => expect(error.status).toBe(404)
    });

    http.expectOne(`${endpoint}/missing`).flush({}, {
      status: 404,
      statusText: 'Not Found'
    });
  });

  it('propagates order conflicts', () => {
    service.createOrder({
      customerReference: 'REF',
      sku: 'SKU',
      quantity: 1
    }).subscribe({
      error: error => expect(error.status).toBe(409)
    });

    http.expectOne(endpoint).flush({}, {
      status: 409,
      statusText: 'Conflict'
    });
  });
});
