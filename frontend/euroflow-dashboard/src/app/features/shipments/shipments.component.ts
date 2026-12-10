import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal
} from '@angular/core';

import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/auth/auth.service';
import { Permission, Permissions } from '../../core/auth/auth.permissions';
import { resolveApiError } from '../../core/http/api-error';
import {
  FormBuilder,
  ReactiveFormsModule,
  Validators
} from '@angular/forms';

import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';

import {
  Shipment,
  ShipmentAction,
  ShipmentStatus,
  SHIPMENT_STATUSES,
  SHIPMENT_STATUS_LABELS,
  SHIPMENT_ACTION_LABELS,
  getAvailableShipmentActions,
  isShipmentActionAllowed,
  isValidShipmentIdentifier
} from '../../core/models/shipment.model';

import {
  ShipmentApiService
} from '../../core/services/shipment-api.service';

import {
  ShipmentStatusComponent
} from '../../shared/components/shipment-status.component';

import {
  ShipmentLifecycleComponent
} from '../../shared/components/shipment-lifecycle.component';

@Component({
  selector: 'app-shipments',
  imports: [
    DatePipe,
    ReactiveFormsModule,
    ShipmentStatusComponent,
    ShipmentLifecycleComponent
  ],
  templateUrl: './shipments.component.html',
  styleUrl: './shipments.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ShipmentsComponent implements OnInit {
  private readonly api = inject(ShipmentApiService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly shipments = signal<readonly Shipment[]>([]);
  protected readonly selectedShipment = signal<Shipment | null>(null);

  protected readonly loading = signal(false);
  protected readonly tracking = signal(false);
  protected readonly executing = signal(false);
  protected readonly recovering = signal(false);
  protected readonly authenticationRequired = signal(false);

  private readonly recoveryPermission =
    signal<Permission>(Permissions.ShipmentsRead);

  protected readonly busy = computed(
    () => this.loading() ||
          this.tracking() ||
          this.executing() ||
          this.recovering()
  );

  protected readonly error = signal('');
  protected readonly success = signal('');

  protected readonly search = signal('');
  protected readonly statusFilter = signal<ShipmentStatus | 'ALL'>('ALL');

  protected readonly statuses = SHIPMENT_STATUSES;
  protected readonly statusLabels = SHIPMENT_STATUS_LABELS;
  protected readonly actionLabels = SHIPMENT_ACTION_LABELS;

  protected readonly trackingForm = this.fb.group({
    mode: this.fb.control<'tracking' | 'order'>('tracking'),
    value: ['', [Validators.required, Validators.maxLength(100)]]
  });

  protected readonly filteredShipments = computed(() => {
    const query = this.search().trim().toLowerCase();
    const status = this.statusFilter();

    return this.shipments().filter(shipment => {
      const matchesStatus =
        status === 'ALL' || shipment.status === status;

      const matchesSearch =
        !query ||
        shipment.id.toLowerCase().includes(query) ||
        shipment.orderId.toLowerCase().includes(query) ||
        shipment.trackingNumber.toLowerCase().includes(query);

      return matchesStatus && matchesSearch;
    });
  });

  protected readonly total = computed(
    () => this.shipments().length
  );

  protected readonly inTransit = computed(
    () => this.shipments().filter(shipment =>
      shipment.status === 'IN_TRANSIT' ||
      shipment.status === 'OUT_FOR_DELIVERY'
    ).length
  );

  protected readonly delivered = computed(
    () => this.shipments().filter(
      shipment => shipment.status === 'DELIVERED'
    ).length
  );

  protected readonly exceptions = computed(
    () => this.shipments().filter(shipment =>
      shipment.status === 'DELIVERY_FAILED' ||
      shipment.status === 'CANCELLED'
    ).length
  );

  protected readonly availableActions = computed(() => {
    const shipment = this.selectedShipment();

    return shipment
      ? getAvailableShipmentActions(shipment.status)
      : [];
  });

  ngOnInit(): void {
    this.loadShipments();
  }

  protected loadShipments(): void {
    if (this.busy()) {
      return;
    }

    this.recoveryPermission.set(Permissions.ShipmentsRead);
    this.loading.set(true);
    this.error.set('');
    this.authenticationRequired.set(false);

    this.api.getShipments()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: shipments => {
          this.shipments.set(shipments);

          const selected = this.selectedShipment();

          if (selected) {
            this.selectedShipment.set(
              shipments.find(item => item.id === selected.id) ?? null
            );
          }
        },
        error: error => this.handleError(error)
      });
  }

  protected trackShipment(): void {
    if (this.busy()) {
      return;
    }

    this.trackingForm.markAllAsTouched();

    if (this.trackingForm.invalid) {
      return;
    }

    const { mode, value } = this.trackingForm.getRawValue();
    const identifier = value.trim();

    this.error.set('');
    this.authenticationRequired.set(false);
    this.success.set('');

    if (!identifier) {
      this.error.set('Enter a shipment tracking identifier.');
      return;
    }

    if (mode === 'order' && !isValidShipmentIdentifier(identifier)) {
      this.error.set('Enter a valid order UUID.');
      return;
    }

    this.recoveryPermission.set(Permissions.ShipmentsRead);
    this.tracking.set(true);
    this.selectedShipment.set(null);

    const request = mode === 'order'
      ? this.api.getShipmentByOrder(identifier)
      : this.api.getShipmentByTrackingNumber(identifier);

    request
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.tracking.set(false))
      )
      .subscribe({
        next: shipment => {
          this.upsertShipment(shipment);
          this.selectedShipment.set(shipment);
          this.success.set('Shipment located successfully.');
        },
        error: error => this.handleError(error)
      });
  }

  protected selectShipment(shipment: Shipment): void {
    if (!this.busy()) {
      this.selectedShipment.set(shipment);
      this.error.set('');
      this.authenticationRequired.set(false);
      this.success.set('');
    }
  }

  protected executeAction(action: ShipmentAction): void {
    const shipment = this.selectedShipment();

    if (
      !shipment ||
      this.busy() ||
      !isShipmentActionAllowed(shipment.status, action)
    ) {
      return;
    }

    if (
      action === 'CANCEL' &&
      !window.confirm('Cancel this shipment?')
    ) {
      return;
    }

    this.recoveryPermission.set(Permissions.ShipmentsWrite);
    this.executing.set(true);
    this.error.set('');
    this.authenticationRequired.set(false);
    this.success.set('');

    this.api.executeAction(shipment.id, action)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.executing.set(false))
      )
      .subscribe({
        next: updated => {
          this.selectedShipment.set(updated);

          this.upsertShipment(updated);

          this.success.set(
            `Shipment updated: ${SHIPMENT_STATUS_LABELS[updated.status]}.`
          );
        },
        error: error => this.handleError(error)
      });
  }

  protected updateSearch(value: string): void {
    this.search.set(value);
  }

  protected updateStatusFilter(value: string): void {
    if (value === 'ALL') {
      this.statusFilter.set('ALL');
      return;
    }

    const status = SHIPMENT_STATUSES.find(item => item === value);

    if (status) {
      this.statusFilter.set(status);
    }
  }

  private upsertShipment(shipment: Shipment): void {
    this.shipments.update(shipments =>
      shipments.some(item => item.id === shipment.id)
        ? shipments.map(item =>
            item.id === shipment.id ? shipment : item
          )
        : [shipment, ...shipments]
    );
  }

  protected async recoverAuthentication(): Promise<void> {
    if (this.busy() || !this.authenticationRequired()) {
      return;
    }

    this.recovering.set(true);

    try {
      if (this.auth.isAuthenticated()) {
        await this.auth.requestPermission(
          this.recoveryPermission()
        );
      } else {
        await this.auth.login();
      }
    } catch {
      this.error.set(
        'Authentication recovery failed. Please sign in again.'
      );
    } finally {
      this.recovering.set(false);
    }
  }

  private handleError(error: unknown): void {
    const resolved = resolveApiError(error);

    this.authenticationRequired.set(
      resolved.authenticationRequired
    );
    if (error instanceof HttpErrorResponse) {
      switch (error.status) {
        case 401:
          this.error.set('Authentication required. Sign in again.');
          return;
        case 403:
          this.error.set('You do not have the required shipment permission.');
          return;
        case 404:
          this.error.set('Shipment not found.');
          return;
        case 409:
          this.error.set(
            'Shipment state conflict. Refresh shipments before retrying.'
          );
          return;
        case 0:
          this.error.set('Shipment service is unavailable.');
          return;
      }
    }

    this.error.set(resolved.message);
  }
}
