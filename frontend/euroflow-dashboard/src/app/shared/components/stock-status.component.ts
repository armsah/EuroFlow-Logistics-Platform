import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input
} from '@angular/core';

import {
  resolveStockStatus
} from '../../core/models/inventory.model';

@Component({
  selector: 'app-stock-status',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span
      class="stock-badge"
      [class.available]="status() === 'AVAILABLE'"
      [class.low]="status() === 'LOW_STOCK'"
      [class.unavailable]="status() === 'OUT_OF_STOCK'">
      {{ label() }}
    </span>
  `,
  styles: [`
    .stock-badge {
      display: inline-block;
      padding: 5px 10px;
      border-radius: 6px;
      font-size: 12px;
      font-weight: 600;
      white-space: nowrap;
    }

    .available {
      background: #dcfce7;
      color: #166534;
    }

    .low {
      background: #fef3c7;
      color: #92400e;
    }

    .unavailable {
      background: #fee2e2;
      color: #991b1b;
    }
  `]
})
export class StockStatusComponent {
  readonly availableQuantity = input.required<number>();

  protected readonly status = computed(
    () => resolveStockStatus(this.availableQuantity())
  );

  protected readonly label = computed(() => {
    switch (this.status()) {
      case 'AVAILABLE':
        return 'Available';

      case 'LOW_STOCK':
        return 'Low stock';

      case 'OUT_OF_STOCK':
        return 'Out of stock';
    }
  });
}
