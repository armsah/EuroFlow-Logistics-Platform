import { ChangeDetectionStrategy, Component } from '@angular/core';

import {
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
  ],
  templateUrl: './app.html',
  styleUrl: './app.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class App {
  protected readonly navigation = [
    {
      label: 'Dashboard',
      route: '/dashboard',
      icon: 'DB',
    },
    {
      label: 'Orders',
      route: '/orders',
      icon: 'OR',
    },
    {
      label: 'Inventory',
      route: '/inventory',
      icon: 'IN',
    },
    {
      label: 'Shipments',
      route: '/shipments',
      icon: 'SH',
    },
  ] as const;
}
