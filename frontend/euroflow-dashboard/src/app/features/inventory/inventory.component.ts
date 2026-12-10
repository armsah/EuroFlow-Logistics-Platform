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

import {
  Observable,
  finalize
} from 'rxjs';

import {
  InventoryItem,
  StockStatus,
  resolveStockStatus,
  calculateReservationPercentage
} from '../../core/models/inventory.model';

import {
  InventoryApiService
} from '../../core/services/inventory-api.service';

import {
  ApiError,
  resolveApiError
} from '../../core/http/api-error';

import {
  StockStatusComponent
} from '../../shared/components/stock-status.component';

import { AuthService } from '../../core/auth/auth.service';

import {
  Permission,
  Permissions
} from '../../core/auth/auth.permissions';

@Component({
  selector: 'app-inventory',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    DatePipe,
    StockStatusComponent
  ],
  templateUrl: './inventory.component.html',
  styleUrl: './inventory.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class InventoryComponent implements OnInit {
  private readonly api = inject(InventoryApiService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly items =
    signal<readonly InventoryItem[]>([]);

  protected readonly loading = signal(false);
  protected readonly submitting = signal(false);
  protected readonly replenishing = signal(false);
  protected readonly recovering = signal(false);
  protected readonly loaded = signal(false);

  protected readonly error = signal<ApiError | null>(null);
  protected readonly success = signal('');
  protected readonly search = signal('');

  protected readonly stockFilter =
    signal<StockStatus | 'ALL'>('ALL');

  private readonly recoveryPermission =
    signal<Permission>(Permissions.InventoryRead);

  protected readonly busy = computed(
    () => this.loading() ||
          this.submitting() ||
          this.replenishing() ||
          this.recovering()
  );

  protected readonly createForm = this.fb.nonNullable.group({
    sku: [
      '',
      [
        Validators.required,
        Validators.maxLength(100),
        Validators.pattern(/\S/)
      ]
    ],
    initialQuantity: [
      0,
      [
        Validators.required,
        Validators.min(0),
        Validators.max(2147483647),
        Validators.pattern(/^\d+$/)
      ]
    ]
  });

  protected readonly replenishForm =
    this.fb.nonNullable.group({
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

  protected readonly totalStock = computed(
    () => this.items().reduce(
      (total, item) => total + item.totalQuantity,
      0
    )
  );

  protected readonly reservedStock = computed(
    () => this.items().reduce(
      (total, item) => total + item.reservedQuantity,
      0
    )
  );

  protected readonly availableStock = computed(
    () => this.items().reduce(
      (total, item) => total + item.availableQuantity,
      0
    )
  );

  protected readonly lowStockCount = computed(
    () => this.items().filter(
      item => resolveStockStatus(
        item.availableQuantity
      ) !== 'AVAILABLE'
    ).length
  );

  protected readonly filteredItems = computed(() => {
    const query = this.search().trim().toLowerCase();
    const filter = this.stockFilter();

    return this.items().filter(item => {
      const matchesSearch =
        item.sku.toLowerCase().includes(query) ||
        item.id.toLowerCase().includes(query);

      const matchesStatus =
        filter === 'ALL' ||
        resolveStockStatus(item.availableQuantity) === filter;

      return matchesSearch && matchesStatus;
    });
  });

  ngOnInit(): void {
    this.loadItems();
  }

  protected loadItems(): void {
    if (this.busy()) {
      return;
    }

    this.loading.set(true);
    this.error.set(null);
    this.recoveryPermission.set(Permissions.InventoryRead);

    this.api.getItems().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))
    ).subscribe({
      next: items => {
        this.items.set(items);
        this.loaded.set(true);
      },
      error: error => {
        this.error.set(resolveApiError(error));
      }
    });
  }

  protected createItem(): void {
    if (this.busy()) {
      return;
    }

    if (this.createForm.invalid) {
      this.createForm.markAllAsTouched();
      return;
    }

    const values = this.createForm.getRawValue();

    this.submitting.set(true);

    this.executeMutation(
      this.api.createItem({
        sku: values.sku.trim(),
        initialQuantity: values.initialQuantity
      }),
      this.submitting,
      item => {
        this.createForm.reset({
          sku: '',
          initialQuantity: 0
        });

        return `Inventory item ${item.sku} created successfully.`;
      }
    );
  }

  protected replenishStock(): void {
    if (this.busy()) {
      return;
    }

    if (this.replenishForm.invalid) {
      this.replenishForm.markAllAsTouched();
      return;
    }

    const values = this.replenishForm.getRawValue();

    this.replenishing.set(true);

    this.executeMutation(
      this.api.replenish({
        sku: values.sku.trim(),
        quantity: values.quantity
      }),
      this.replenishing,
      item => {
        this.replenishForm.reset({
          sku: '',
          quantity: 1
        });

        return `Stock replenished successfully for ${item.sku}.`;
      }
    );
  }

  private executeMutation(
    request: Observable<InventoryItem>,
    pending: ReturnType<typeof signal<boolean>>,
    onSuccess: (item: InventoryItem) => string
  ): void {
    this.error.set(null);
    this.success.set('');
    this.recoveryPermission.set(Permissions.InventoryWrite);

    request.pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => pending.set(false))
    ).subscribe({
      next: item => {
        this.items.update(items => [
          item,
          ...items.filter(existing => existing.id !== item.id)
        ]);

        this.success.set(onSuccess(item));
      },
      error: error => {
        this.error.set(resolveApiError(error));
      }
    });
  }

  protected selectForReplenishment(item: InventoryItem): void {
    if (!this.busy()) {
      this.replenishForm.patchValue({
        sku: item.sku
      });
    }
  }

  protected reservationPercentage(item: InventoryItem): number {
    return calculateReservationPercentage(item);
  }

  protected updateSearch(event: Event): void {
    this.search.set(
      (event.target as HTMLInputElement).value
    );
  }

  protected updateStockFilter(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;

    if (
      value === 'ALL' ||
      value === 'AVAILABLE' ||
      value === 'LOW_STOCK' ||
      value === 'OUT_OF_STOCK'
    ) {
      this.stockFilter.set(value);
    }
  }

  protected async recoverAuthentication(): Promise<void> {
    if (this.busy()) {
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
