import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal
} from '@angular/core';

import { DatePipe } from '@angular/common';

import {
  FormBuilder,
  ReactiveFormsModule,
  Validators
} from '@angular/forms';

import {
  takeUntilDestroyed
} from '@angular/core/rxjs-interop';

import { finalize } from 'rxjs';

import {
  Order,
  OrderStatus,
  CreateOrderRequest
} from '../../core/models/order.model';

import {
  OrderApiService
} from '../../core/services/order-api.service';

import {
  ApiError,
  resolveApiError
} from '../../core/http/api-error';

import {
  OrderStatusComponent
} from '../../shared/components/order-status.component';

import { AuthService } from '../../core/auth/auth.service';

import {
  Permission,
  Permissions
} from '../../core/auth/auth.permissions';

@Component({
  selector: 'app-orders',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    DatePipe,
    OrderStatusComponent
  ],
  templateUrl: './orders.component.html',
  styleUrl: './orders.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class OrdersComponent implements OnInit {
  private readonly api = inject(OrderApiService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly orders = signal<readonly Order[]>([]);
  protected readonly loading = signal(false);
  protected readonly submitting = signal(false);
  protected readonly recovering = signal(false);
  protected readonly loaded = signal(false);

  protected readonly error = signal<ApiError | null>(null);
  protected readonly success = signal('');
  protected readonly search = signal('');
  protected readonly statusFilter = signal<OrderStatus | 'ALL'>('ALL');

  private readonly recoveryPermission =
    signal<Permission>(Permissions.OrdersRead);

  protected readonly statuses: readonly OrderStatus[] = [
    'CREATED',
    'INVENTORY_RESERVED',
    'INVENTORY_REJECTED',
    'SHIPMENT_CREATED',
    'SHIPPED',
    'DELIVERED',
    'CANCELLED'
  ];

  protected readonly form = this.fb.nonNullable.group({
    customerReference: [
      '',
      [
        Validators.required,
        Validators.maxLength(100),
        Validators.pattern(/\S/)
      ]
    ],
    sku: [
      '',
      [
        Validators.required,
        Validators.maxLength(100),
        Validators.pattern(/\S/)
      ]
    ],
    quantity: [
      1,
      [
        Validators.required,
        Validators.min(1),
        Validators.max(2147483647),
        Validators.pattern(/^\d+$/)
      ]
    ]
  });

  protected readonly filteredOrders = computed(() => {
    const query = this.search().trim().toLowerCase();
    const status = this.statusFilter();

    return this.orders().filter(order => {
      const matchesStatus =
        status === 'ALL' || order.status === status;

      const matchesSearch = [
        order.id,
        order.customerReference,
        order.sku ?? ''
      ].some(value =>
        value.toLowerCase().includes(query)
      );

      return matchesStatus && matchesSearch;
    });
  });

  protected readonly deliveredCount = computed(
    () => this.orders().filter(
      order => order.status === 'DELIVERED'
    ).length
  );

  protected readonly rejectedCount = computed(
    () => this.orders().filter(
      order => order.status === 'INVENTORY_REJECTED' ||
               order.status === 'CANCELLED'
    ).length
  );

  ngOnInit(): void {
    this.loadOrders();
  }

  protected loadOrders(): void {
    if (this.loading() || this.submitting()) {
      return;
    }

    this.loading.set(true);
    this.error.set(null);
    this.recoveryPermission.set(Permissions.OrdersRead);

    this.api.getOrders().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))
    ).subscribe({
      next: orders => {
        this.orders.set(orders);
        this.loaded.set(true);
      },
      error: error => {
        this.error.set(resolveApiError(error));
      }
    });
  }

  protected createOrder(): void {
    if (this.submitting() || this.loading()) {
      return;
    }

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const values = this.form.getRawValue();

    const request: CreateOrderRequest = {
      customerReference: values.customerReference.trim(),
      sku: values.sku.trim(),
      quantity: values.quantity
    };

    this.submitting.set(true);
    this.error.set(null);
    this.success.set('');
    this.recoveryPermission.set(Permissions.OrdersWrite);

    this.api.createOrder(request).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.submitting.set(false))
    ).subscribe({
      next: order => {
        this.orders.update(orders => [
          order,
          ...orders.filter(existing => existing.id !== order.id)
        ]);

        this.form.reset({
          customerReference: '',
          sku: '',
          quantity: 1
        });

        this.success.set(
          `Order ${order.customerReference} created successfully.`
        );
      },
      error: error => {
        this.error.set(resolveApiError(error));
      }
    });
  }

  protected updateSearch(event: Event): void {
    this.search.set(
      (event.target as HTMLInputElement).value
    );
  }

  protected updateStatus(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;

    if (value === 'ALL') {
      this.statusFilter.set('ALL');
    } else if (this.statuses.includes(value as OrderStatus)) {
      this.statusFilter.set(value as OrderStatus);
    }
  }

  protected async recoverAuthentication(): Promise<void> {
    if (this.recovering()) {
      return;
    }

    this.recovering.set(true);

    try {
      if (!this.auth.isAuthenticated()) {
        await this.auth.login();
      } else {
        await this.auth.requestPermission(
          this.recoveryPermission()
        );
      }
    } catch {
      this.error.set({
        message: 'Authentication recovery failed. Sign out and sign in again.',
        authenticationRequired: false,
        retryable: false
      });
    } finally {
      this.recovering.set(false);
    }
  }
}
