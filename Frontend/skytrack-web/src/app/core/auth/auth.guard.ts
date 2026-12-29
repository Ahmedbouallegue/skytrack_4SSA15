import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AppRole, AuthService } from './auth.service';

export const rolesGuard = (...roles: AppRole[]): CanActivateFn => () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!auth.authenticated() || !auth.role()) return router.createUrlTree(['/login']);
  return roles.some(role => auth.hasRole(role)) || router.createUrlTree(['/admin']);
};
