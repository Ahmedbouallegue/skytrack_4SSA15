import { Routes } from '@angular/router';
import { rolesGuard } from '../../core/auth/auth.guard';

export const ADMIN_ROUTES: Routes = [
  {
    path: 'analyses',
    title: 'Analyse météo · SkyTrack',
    loadComponent: () => import('./pages/weather-analytics.page').then(m => m.WeatherAnalyticsPage),
  },
  {
    path: 'preferences',
    canActivate: [rolesGuard('admin')],
    title: 'Préférences · SkyTrack',
    loadComponent: () => import('./pages/admin/preferences.page').then((m) => m.PreferencesPage),
  },
];
