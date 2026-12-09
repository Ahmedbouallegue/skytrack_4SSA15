import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'villes',
    title: 'Villes et régions · SkyTrack',
    loadComponent: () => import('./pages/admin/city-list.page').then((m) => m.CityListPage),
  },
];
