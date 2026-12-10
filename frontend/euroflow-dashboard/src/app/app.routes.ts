import { Routes } from '@angular/router';

import {
  authGuard,
  guestGuard
} from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: '',
    redirectTo: 'dashboard',
    pathMatch: 'full'
  },
  {
    path: 'login',
    title: 'Sign In | EuroFlow',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./core/auth/login.component')
        .then(m => m.LoginComponent)
  },
  {
    path: 'dashboard',
    title: 'Dashboard | EuroFlow',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/dashboard/dashboard.component')
        .then(m => m.DashboardComponent)
  },
  {
    path: 'orders',
    title: 'Orders | EuroFlow',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/orders/orders.component')
        .then(m => m.OrdersComponent)
  },
  {
    path: 'inventory',
    title: 'Inventory | EuroFlow',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/inventory/inventory.component')
        .then(m => m.InventoryComponent)
  },
  {
    path: 'shipments',
    title: 'Shipments | EuroFlow',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/shipments/shipments.component')
        .then(m => m.ShipmentsComponent)
  },
  {
    path: '**',
    redirectTo: 'dashboard'
  }
];
