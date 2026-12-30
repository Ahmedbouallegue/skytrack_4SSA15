import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'evenements',
    title: 'Événements · SkyTrack',
    loadComponent: () => import('./pages/admin/event.page').then((m) => m.EventPage),
  },
];
