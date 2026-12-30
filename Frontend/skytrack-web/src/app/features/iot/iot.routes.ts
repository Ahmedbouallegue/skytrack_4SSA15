import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'stations',
    title: 'Stations IoT · SkyTrack',
    loadComponent: () => import('./pages/admin/station-list.page').then((m) => m.StationListPage),
  },
];
