import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'evenements',
    title: 'Événements · SkyTrack',
    loadComponent: () => import('./pages/admin/event-list.page').then((m) => m.EventListPage),
  },
  {
    path: 'evenements/:id',
    title: 'Détail de l’événement · SkyTrack',
    loadComponent: () => import('./pages/admin/event-detail.page').then((m) => m.EventDetailPage),
  },
];
