import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    redirectTo: 'dashboard',
  },
  {
    path: 'dashboard',
    title: 'Dashboard | EuroFlow',
    loadComponent: () =>
      import('./features/dashboard/dashboard.component')
        .then(module => module.DashboardComponent),
  },
  {
    path: 'orders',
    title: 'Orders | EuroFlow',
    loadComponent: () =>
      import('./features/orders/orders.component')
        .then(module => module.OrdersComponent),
  },
  {
    path: 'inventory',
    title: 'Inventory | EuroFlow',
    loadComponent: () =>
      import('./features/inventory/inventory.component')
        .then(module => module.InventoryComponent),
  },
  {
    path: 'shipments',
    title: 'Shipments | EuroFlow',
    loadComponent: () =>
      import('./features/shipments/shipments.component')
        .then(module => module.ShipmentsComponent),
  },
  {
    path: '**',
    redirectTo: 'dashboard',
  },
];
