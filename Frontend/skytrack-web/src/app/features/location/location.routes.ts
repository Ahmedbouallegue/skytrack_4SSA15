import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'villes',
    title: 'Villes et régions · SkyTrack',
    loadComponent: () => import('./pages/admin/city-list.page').then((m) => m.CityListPage),
  },
  {
    path: 'villes/:id',
    title: 'Détail de la ville · SkyTrack',
    loadComponent: () => import('./pages/admin/city-detail.page').then((m) => m.CityDetailPage),
  },
];
