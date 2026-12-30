import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'alertes',
    title: 'Alertes · SkyTrack',
    loadComponent: () => import('./pages/admin/alert-list.page').then((m) => m.AlertListPage),
  },
];
