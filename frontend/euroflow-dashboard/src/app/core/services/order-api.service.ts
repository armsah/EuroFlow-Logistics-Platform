import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

import { API_CONFIGURATION } from '../config/api.config';

import {
  CreateOrderRequest,
  Order
} from '../models/order.model';

@Injectable({ providedIn: 'root' })
export class OrderApiService {
  private readonly http = inject(HttpClient);
  private readonly config = inject(API_CONFIGURATION);

  getOrders(): Observable<readonly Order[]> {
    return this.http.get<readonly Order[]>(
      this.config.orders
    );
  }

  getOrder(id: string): Observable<Order> {
    return this.http.get<Order>(
      `${this.config.orders}/${encodeURIComponent(id)}`
    );
  }

  createOrder(request: CreateOrderRequest): Observable<Order> {
    return this.http.post<Order>(
      this.config.orders,
      request
    );
  }
}
