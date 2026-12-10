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
  selector: 'app-shipment-lifecycle',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ol class="lifecycle" aria-label="Shipment lifecycle">
      @for (step of steps; track step; let index = $index) {
        <li
          [class.completed]="index < currentIndex()"
          [class.current]="index === currentIndex()"
          [attr.aria-current]="
            index === currentIndex() ? 'step' : null
          "
        >
          <span class="indicator">{{ index + 1 }}</span>
          <span>{{ labels[step] }}</span>
        </li>
      }
    </ol>

    @if (status() === 'DELIVERY_FAILED') {
      <p class="exception" role="status">
        Delivery failed. A delivery retry is required.
      </p>
    }

    @if (status() === 'CANCELLED') {
      <p class="exception" role="status">
        Shipment cancelled.
      </p>
    }
  `,
  styles: [`
    .lifecycle {
      display: flex;
      flex-wrap: wrap;
      gap: 1rem;
      padding: 0;
      list-style: none;
    }

    li {
      display: flex;
      flex: 1;
      min-width: 110px;
      flex-direction: column;
      align-items: center;
      gap: 0.5rem;
      text-align: center;
      color: #64748b;
      font-size: 0.85rem;
    }

    .indicator {
      display: grid;
      place-items: center;
      width: 2rem;
      height: 2rem;
      border-radius: 50%;
      background: #e2e8f0;
    }

    .completed .indicator {
      background: #166534;
      color: white;
    }

    .current .indicator {
      background: #2454a6;
      color: white;
    }

    .current {
      color: #2454a6;
      font-weight: 700;
    }

    .exception {
      color: #991b1b;
      font-weight: 600;
    }
  `]
})
export class ShipmentLifecycleComponent {
  readonly status = input.required<ShipmentStatus>();

  protected readonly labels = SHIPMENT_STATUS_LABELS;

  protected readonly steps: readonly ShipmentStatus[] = [
    'CREATED',
    'READY_FOR_DISPATCH',
    'IN_TRANSIT',
    'OUT_FOR_DELIVERY',
    'DELIVERED'
  ];

  protected readonly currentIndex = computed(() => {
    const status = this.status();

    if (status === 'DELIVERY_FAILED') {
      return 3;
    }

    return this.steps.indexOf(status);
  });
}
