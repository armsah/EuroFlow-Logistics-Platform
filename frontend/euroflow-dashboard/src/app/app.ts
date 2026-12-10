import {
  ChangeDetectionStrategy,
  Component,
  inject,
  signal
} from '@angular/core';

import {
  RouterLink,
  RouterLinkActive,
  RouterOutlet
} from '@angular/router';

import { AuthService } from './core/auth/auth.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive
  ],
  templateUrl: './app.html',
  styleUrl: './app.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly authError = signal('');

  protected readonly navigation = [
    { label: 'Dashboard', route: '/dashboard', icon: 'DB' },
    { label: 'Orders', route: '/orders', icon: 'OR' },
    { label: 'Inventory', route: '/inventory', icon: 'IN' },
    { label: 'Shipments', route: '/shipments', icon: 'SH' }
  ] as const;

  protected async signOut(): Promise<void> {
    this.authError.set('');

    try {
      await this.auth.logout();
    } catch {
      this.authError.set('Sign-out failed. Please try again.');
    }
  }
}
