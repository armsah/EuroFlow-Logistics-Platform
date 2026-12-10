import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input
} from '@angular/core';

import {
  ShipmentStatus,
  SHIPMENT_STATUS_LABELS
} from '../../core/models/shipment.model';

@Component({
  selector: 'app-shipment-status',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span
      class="status-badge"
      [class.success]="status() === 'DELIVERED'"
      [class.danger]="status() === 'DELIVERY_FAILED'"
      [class.cancelled]="status() === 'CANCELLED'"
      [class.active]="active()"
    >
      {{ label() }}
    </span>
  `,
  styles: [`
    .status-badge {
      display: inline-flex;
      padding: 0.4rem 0.75rem;
      border-radius: 0.4rem;
      background: #e8edf5;
      color: #34445c;
      font-size: 0.8rem;
      font-weight: 600;
      white-space: nowrap;
    }

    .success {
      background: #dcfce7;
      color: #166534;
    }

    .danger {
      background: #fee2e2;
      color: #991b1b;
    }

    .cancelled {
      background: #e5e7eb;
      color: #374151;
    }

    .active {
      background: #dbeafe;
      color: #1e40af;
    }
  `]
})
export class ShipmentStatusComponent {
  readonly status = input.required<ShipmentStatus>();

  protected readonly label = computed(
    () => SHIPMENT_STATUS_LABELS[this.status()]
  );

  protected readonly active = computed(
    () => [
      'READY_FOR_DISPATCH',
      'IN_TRANSIT',
      'OUT_FOR_DELIVERY'
    ].includes(this.status())
  );
}
