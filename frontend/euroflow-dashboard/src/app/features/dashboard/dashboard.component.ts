import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

interface DashboardModule {
  readonly title: string;
  readonly description: string;
  readonly route: string;
  readonly label: string;
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DashboardComponent {
  protected readonly modules: readonly DashboardModule[] = [
    {
      title: 'Order Management',
      description:
        'Manage customer orders and monitor order lifecycle progression.',
      route: '/orders',
      label: 'OMS',
    },
    {
      title: 'Inventory Management',
      description:
        'Monitor stock availability, reservations and replenishment.',
      route: '/inventory',
      label: 'IMS',
    },
    {
      title: 'Shipment Management',
      description:
        'Track shipment preparation, dispatch and delivery operations.',
      route: '/shipments',
      label: 'TMS',
    },
  ];
}
