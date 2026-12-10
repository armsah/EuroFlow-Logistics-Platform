import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

import { API_CONFIGURATION } from '../config/api.config';

import {
  InventoryItem,
  CreateInventoryItemRequest,
  ReplenishInventoryRequest
} from '../models/inventory.model';

@Injectable({ providedIn: 'root' })
export class InventoryApiService {
  private readonly http = inject(HttpClient);
  private readonly config = inject(API_CONFIGURATION);

  getItems(): Observable<readonly InventoryItem[]> {
    return this.http.get<readonly InventoryItem[]>(
      this.config.inventory
    );
  }

  getItem(id: string): Observable<InventoryItem> {
    return this.http.get<InventoryItem>(
      `${this.config.inventory}/${encodeURIComponent(id)}`
    );
  }

  createItem(
    request: CreateInventoryItemRequest
  ): Observable<InventoryItem> {
    return this.http.post<InventoryItem>(
      this.config.inventory,
      request
    );
  }

  replenish(
    request: ReplenishInventoryRequest
  ): Observable<InventoryItem> {
    return this.http.post<InventoryItem>(
      `${this.config.inventory}/replenishments`,
      request
    );
  }
}
