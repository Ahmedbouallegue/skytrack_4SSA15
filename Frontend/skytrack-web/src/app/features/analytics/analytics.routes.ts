import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'preferences',
    title: 'Préférences · SkyTrack',
    loadComponent: () => import('./pages/admin/preferences.page').then((m) => m.PreferencesPage),
  },
];
