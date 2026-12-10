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

import { ShipmentApiService } from './shipment-api.service';
import { Shipment } from '../models/shipment.model';

describe('ShipmentApiService', () => {
  let service: ShipmentApiService;
  let http: HttpTestingController;

  const endpoint = '/api/v1/shipments';

  const shipment: Shipment = {
    id: 'shipment-1',
    orderId: 'order-1',
    trackingNumber: 'EF-TEST-001',
    status: 'CREATED',
    createdAt: '2026-01-01T10:00:00Z',
    version: 0
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    service = TestBed.inject(ShipmentApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it('retrieves shipment records', () => {
    service.getShipments().subscribe(result => {
      expect(result).toEqual([shipment]);
    });

    const request = http.expectOne(endpoint);

    expect(request.request.method).toBe('GET');
    request.flush([shipment]);
  });

  it('retrieves a shipment by identifier', () => {
    service.getShipment(shipment.id).subscribe(result => {
      expect(result).toEqual(shipment);
    });

    const request = http.expectOne(`${endpoint}/${shipment.id}`);

    expect(request.request.method).toBe('GET');
    request.flush(shipment);
  });

  it('retrieves a shipment by order identifier', () => {
    service.getShipmentByOrder(shipment.orderId).subscribe(result => {
      expect(result).toEqual(shipment);
    });

    const request = http.expectOne(
      `${endpoint}/orders/${shipment.orderId}`
    );

    expect(request.request.method).toBe('GET');
    request.flush(shipment);
  });

  it('tracks a shipment by tracking number', () => {
    service.getShipmentByTrackingNumber(' EF-TEST-001 ')
      .subscribe(result => {
        expect(result).toEqual(shipment);
      });

    const request = http.expectOne(
      req => req.url === `${endpoint}/tracking`
    );

    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('trackingNumber'))
      .toBe('EF-TEST-001');

    request.flush(shipment);
  });

  it('executes a shipment lifecycle action', () => {
    const updated: Shipment = {
      ...shipment,
      status: 'READY_FOR_DISPATCH',
      version: 1
    };

    service.executeAction(shipment.id, 'PREPARE')
      .subscribe(result => {
        expect(result).toEqual(updated);
      });

    const request = http.expectOne(
      `${endpoint}/${shipment.id}/actions`
    );

    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ action: 'PREPARE' });

    request.flush(updated);
  });

  it('propagates shipment not found responses', () => {
    service.getShipment('missing').subscribe({
      next: () => {
        throw new Error('Expected HTTP 404');
      },
      error: error => expect(error.status).toBe(404)
    });

    http.expectOne(`${endpoint}/missing`).flush(null, {
      status: 404,
      statusText: 'Not Found'
    });
  });

  it('propagates lifecycle conflicts', () => {
    service.executeAction(shipment.id, 'DELIVER').subscribe({
      next: () => {
        throw new Error('Expected HTTP 409');
      },
      error: error => expect(error.status).toBe(409)
    });

    http.expectOne(`${endpoint}/${shipment.id}/actions`).flush(null, {
      status: 409,
      statusText: 'Conflict'
    });
  });

  it('does not transmit a client-supplied tenant identifier', () => {
    service.getShipments().subscribe();

    const request = http.expectOne(endpoint);

    expect(request.request.headers.has('X-Tenant-Id')).toBe(false);

    request.flush([]);
  });
});
