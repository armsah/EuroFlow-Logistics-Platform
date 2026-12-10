import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal
} from '@angular/core';

import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, finalize } from 'rxjs';

import { OrderApiService } from '../../core/services/order-api.service';
import { InventoryApiService } from '../../core/services/inventory-api.service';
import { ShipmentApiService } from '../../core/services/shipment-api.service';

import { AuthService } from '../../core/auth/auth.service';
import { Permission, Permissions } from '../../core/auth/auth.permissions';
import { resolveApiError } from '../../core/http/api-error';

interface DashboardModule {
  readonly title: string;
  readonly description: string;
  readonly route: string;
  readonly label: string;
  readonly permission: Permission;
}

interface DashboardMetric {
  readonly count: number | null;
  readonly loading: boolean;
  readonly error: string | null;
  readonly authenticationRequired: boolean;
}

const INITIAL_METRIC: DashboardMetric = {
  count: null,
  loading: false,
  error: null,
  authenticationRequired: false
};

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class DashboardComponent implements OnInit {
  private readonly ordersApi = inject(OrderApiService);
  private readonly inventoryApi = inject(InventoryApiService);
  private readonly shipmentsApi = inject(ShipmentApiService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly orders = signal<DashboardMetric>(INITIAL_METRIC);
  protected readonly inventory = signal<DashboardMetric>(INITIAL_METRIC);
  protected readonly shipments = signal<DashboardMetric>(INITIAL_METRIC);

  protected readonly renewing = signal(false);
  protected readonly renewalError = signal<string | null>(null);

  protected readonly modules: readonly DashboardModule[] = [
    {
      title: 'Order Management',
      description: 'Manage customer orders and monitor order lifecycle progression.',
      route: '/orders',
      label: 'OMS',
      permission: Permissions.OrdersRead
    },
    {
      title: 'Inventory Management',
      description: 'Monitor stock availability, reservations and replenishment.',
      route: '/inventory',
      label: 'IMS',
      permission: Permissions.InventoryRead
    },
    {
      title: 'Shipment Management',
      description: 'Track shipment preparation, dispatch and delivery operations.',
      route: '/shipments',
      label: 'TMS',
      permission: Permissions.ShipmentsRead
    }
  ];

  ngOnInit(): void {
    this.refresh();
  }

  protected metricFor(label: string): DashboardMetric {
    switch (label) {
      case 'OMS':
        return this.orders();
      case 'IMS':
        return this.inventory();
      default:
        return this.shipments();
    }
  }

  protected refresh(): void {
    if (
      this.renewing() ||
      this.orders().loading ||
      this.inventory().loading ||
      this.shipments().loading
    ) {
      return;
    }

    this.load(this.ordersApi.getOrders(), this.orders);
    this.load(this.inventoryApi.getItems(), this.inventory);
    this.load(this.shipmentsApi.getShipments(), this.shipments);
  }

  private load<T>(
    source: Observable<readonly T[]>,
    target: ReturnType<typeof signal<DashboardMetric>>
  ): void {
    if (target().loading) {
      return;
    }

    target.set({
      ...INITIAL_METRIC,
      loading: true
    });

    source.pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => {
        target.update(state => ({
          ...state,
          loading: false
        }));
      })
    ).subscribe({
      next: records => {
        target.set({
          count: records.length,
          loading: false,
          error: null,
          authenticationRequired: false
        });
      },
      error: error => {
        const resolved = resolveApiError(error);

        target.set({
          count: null,
          loading: false,
          error: resolved.message,
          authenticationRequired: resolved.authenticationRequired
        });
      }
    });
  }

  protected async renew(permission: Permission): Promise<void> {
    if (this.renewing()) {
      return;
    }

    this.renewing.set(true);
    this.renewalError.set(null);

    try {
      if (this.auth.isAuthenticated()) {
        await this.auth.requestPermission(permission);
      } else {
        await this.auth.login();
      }
    } catch {
      this.renewalError.set(
        'Authentication renewal failed. Please try again.'
      );
    } finally {
      this.renewing.set(false);
    }
  }
}
