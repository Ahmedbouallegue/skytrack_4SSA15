import { Routes } from '@angular/router';
import { AdminLayout } from './layouts/admin-layout/admin-layout';
import { AdminDashboardPage } from './layouts/admin-layout/admin-dashboard.page';
import { ADMIN_ROUTES as ALERT } from './features/alert/alert.routes';
import { ADMIN_ROUTES as ANALYTICS } from './features/analytics/analytics.routes';
import { ADMIN_ROUTES as EVENT } from './features/event/event.routes';
import { ADMIN_ROUTES as FORECAST } from './features/forecast/forecast.routes';
import { ADMIN_ROUTES as IOT } from './features/iot/iot.routes';
import { ADMIN_ROUTES as LOCATION } from './features/location/location.routes';

export const routes: Routes = [
  {
    // shortcut: no roleGuard, the backend has no User Service; add it before exposing this outside a dev machine
    path: 'admin',
    component: AdminLayout,
    children: [
      { path: '', component: AdminDashboardPage, title: 'Tableau de bord · SkyTrack' },
      ...LOCATION, ...FORECAST, ...ALERT, ...IOT, ...ANALYTICS, ...EVENT,
    ],
  },
  { path: '**', redirectTo: 'admin' },
];
