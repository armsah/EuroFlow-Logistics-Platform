import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { API_CONFIGURATION } from '../config/api.config';
import {
  Shipment,
  ShipmentAction,
  ShipmentActionRequest
} from '../models/shipment.model';

@Injectable({ providedIn: 'root' })
export class ShipmentApiService {
  private readonly http = inject(HttpClient);
  private readonly endpoint = inject(API_CONFIGURATION).shipments;

  getShipments(): Observable<readonly Shipment[]> {
    return this.http.get<readonly Shipment[]>(this.endpoint);
  }

  getShipment(id: string): Observable<Shipment> {
    return this.http.get<Shipment>(
      `${this.endpoint}/${encodeURIComponent(id)}`
    );
  }

  getShipmentByOrder(orderId: string): Observable<Shipment> {
    return this.http.get<Shipment>(
      `${this.endpoint}/orders/${encodeURIComponent(orderId)}`
    );
  }

  getShipmentByTrackingNumber(
    trackingNumber: string
  ): Observable<Shipment> {
    const params = new HttpParams().set(
      'trackingNumber',
      trackingNumber.trim()
    );

    return this.http.get<Shipment>(
      `${this.endpoint}/tracking`,
      { params }
    );
  }

  executeAction(
    shipmentId: string,
    action: ShipmentAction
  ): Observable<Shipment> {
    const request: ShipmentActionRequest = { action };

    return this.http.post<Shipment>(
      `${this.endpoint}/${encodeURIComponent(shipmentId)}/actions`,
      request
    );
  }
}
