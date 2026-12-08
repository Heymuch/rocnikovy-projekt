import { Routes } from '@angular/router';
import { Home } from './home/home';
import { roleGuard } from 'src/app/commons/auth/auth.guard';

/**
 * Home zůstává v hlavním balíčku (je to první stránka, kterou uvidí každý).
 * Ostatní stránky se načítají líně přes `loadComponent` – každá dostane
 * vlastní chunk, sdílený kód (např. Leaflet v RouteMap) si builder vyčlení
 * do společného chunku, který se stáhne až při otevření stránky s mapou.
 */
export const routes: Routes = [
  { path: '', component: Home },

  // --- Objednávky (zákazník + admin) ---
  {
    path: 'order-overview',
    loadComponent: () =>
      import('src/app/order/order-overview/order-overview').then((m) => m.OrderOverview),
    canActivate: [roleGuard],
    data: { roles: ['customer', 'admin'] }
  },
  {
    path: 'order-overview/:id',
    loadComponent: () =>
      import('src/app/order/order-detail/order-detail').then((m) => m.OrderDetail),
    canActivate: [roleGuard],
    data: { roles: ['customer', 'admin'] }
  },
  {
    path: 'order-overview/:id/edit',
    loadComponent: () =>
      import('src/app/order/edit-order/edit-order').then((m) => m.EditOrder),
    canActivate: [roleGuard],
    data: { roles: ['customer', 'admin'] }
  },
  {
    path: 'new-order',
    loadComponent: () =>
      import('src/app/order/new-order/new-order').then((m) => m.NewOrder),
    canActivate: [roleGuard],
    data: { roles: ['customer'] }
  },

  // --- Administrace ---
  {
    path: 'train-overview',
    loadComponent: () =>
      import('src/app/train-set/train-overview/train-overview').then((m) => m.TrainOverview),
    canActivate: [roleGuard],
    data: { roles: ['admin'] }
  },
  {
    path: 'train-overview/:id',
    loadComponent: () =>
      import('src/app/train-set/train-detail/train-detail').then((m) => m.TrainDetail),
    canActivate: [roleGuard],
    data: { roles: ['admin'] }
  },
  {
    path: 'users',
    loadComponent: () =>
      import('src/app/users/users-overview').then((m) => m.UsersOverview),
    canActivate: [roleGuard],
    data: { roles: ['admin'] }
  },

  { path: '**', redirectTo: '' },
];
