import { Routes } from '@angular/router';
import { AdminLayout } from './layouts/admin-layout/admin-layout';
import { AdminDashboardPage } from './layouts/admin-layout/admin-dashboard.page';
import { ADMIN_ROUTES as ALERT } from './features/alert/alert.routes';
import { ADMIN_ROUTES as ANALYTICS } from './features/analytics/analytics.routes';
import { ADMIN_ROUTES as EVENT } from './features/event/event.routes';
import { ADMIN_ROUTES as FORECAST } from './features/forecast/forecast.routes';
import { ADMIN_ROUTES as IOT } from './features/iot/iot.routes';
import { ADMIN_ROUTES as LOCATION } from './features/location/location.routes';
import { rolesGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./core/auth/login.page').then(m => m.LoginPage) },
  {
    path: 'admin',
    canActivate: [rolesGuard('admin', 'user')],
    canActivateChild: [rolesGuard('admin', 'user')],
    component: AdminLayout,
    children: [
      { path: '', component: AdminDashboardPage, title: 'Tableau de bord · SkyTrack' },
      ...LOCATION, ...FORECAST, ...ALERT, ...IOT, ...ANALYTICS, ...EVENT,
      {
        path: 'utilisateurs', canActivate: [rolesGuard('admin')], title: 'Utilisateurs · SkyTrack',
        loadComponent: () => import('./features/users/users.page').then(m => m.UsersPage),
      },
      {
        path: 'mon-profil', title: 'Mon profil · SkyTrack',
        loadComponent: () => import('./features/users/my-profile.page').then(m => m.MyProfilePage),
      },
      { path: 'mes-preferences', loadComponent: () => import('./features/analytics/pages/my-preferences.page').then(m => m.MyPreferencesPage) },
    ],
  },
  { path: '**', redirectTo: 'admin' },
];
