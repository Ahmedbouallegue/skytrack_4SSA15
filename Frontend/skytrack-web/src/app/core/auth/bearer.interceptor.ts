import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

export function isGatewayApi(url: string, origin: string): boolean {
  const destination = new URL(url, origin);
  return destination.origin === origin &&
    (destination.pathname === '/api' || destination.pathname.startsWith('/api/'));
}

export const bearerInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isGatewayApi(request.url, window.location.origin)) return next(request);
  const auth = inject(AuthService);
  const router = inject(Router);
  return from(auth.accessToken()).pipe(
    switchMap(token => token
      ? next(request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }))
      : throwError(() => new HttpErrorResponse({ status: 401, url: request.url }))),
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        auth.clearSession();
        void router.navigateByUrl('/login');
      }
      return throwError(() => error);
    }),
  );
};
