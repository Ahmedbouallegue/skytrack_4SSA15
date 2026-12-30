import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'previsions',
    title: 'Prévisions · SkyTrack',
    loadComponent: () => import('./pages/admin/forecast-list.page').then((m) => m.ForecastListPage),
  },
];
