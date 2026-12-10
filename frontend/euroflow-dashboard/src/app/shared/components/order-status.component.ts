import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input
} from '@angular/core';

import {
  OrderStatus,
  ORDER_STATUS_LABELS
} from '../../core/models/order.model';

@Component({
  selector: 'app-order-status',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span
      class="status-badge"
      [class.success]="category() === 'success'"
      [class.warning]="category() === 'warning'"
      [class.danger]="category() === 'danger'"
      [class.progress]="category() === 'progress'">
      {{ label() }}
    </span>
  `,
  styles: [`
    .status-badge {
      display: inline-block;
      padding: 5px 10px;
      border-radius: 6px;
      font-size: 12px;
      font-weight: 600;
      white-space: nowrap;
      background: #e2e8f0;
      color: #334155;
    }

    .success {
      background: #dcfce7;
      color: #166534;
    }

    .warning {
      background: #fef3c7;
      color: #92400e;
    }

    .danger {
      background: #fee2e2;
      color: #991b1b;
    }

    .progress {
      background: #dbeafe;
      color: #1e40af;
    }
  `]
})
export class OrderStatusComponent {
  readonly status = input.required<OrderStatus>();

  protected readonly label = computed(
    () => ORDER_STATUS_LABELS[this.status()] ?? 'Unknown'
  );

  protected readonly category = computed(() => {
    switch (this.status()) {
      case 'DELIVERED':
        return 'success';

      case 'CREATED':
        return 'warning';

      case 'INVENTORY_REJECTED':
      case 'CANCELLED':
        return 'danger';

      default:
        return 'progress';
    }
  });
}
