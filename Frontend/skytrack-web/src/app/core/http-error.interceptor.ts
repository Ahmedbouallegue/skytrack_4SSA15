import { HttpErrorResponse, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { tap } from 'rxjs';
import { environment } from '../../environments/environment';
import { ToastService } from '../shared/components/toast';

/** Les services renvoient soit un ProblemDetail (detail, errors), soit un ApiError (message, validationErrors, details). */
export function errorMessage(err: HttpErrorResponse): string {
  const body = err.error;
  if (!body || typeof body !== 'object') return 'Service injoignable ou réponse illisible';
  const fields = Object.entries({ ...body.errors, ...body.validationErrors }).map(([k, v]) => `${k} : ${v}`);
  const details = [...fields, ...(Array.isArray(body.details) ? body.details : [])];
  const main = body.detail || body.message || body.error || 'Erreur inconnue';
  return details.length ? `${main} (${details.join(', ')})` : main;
}

/** Affiche le résultat HTTP de chaque écriture et de chaque erreur : l'interface sert à tester le backend. */
export const httpErrorInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.url.startsWith(environment.health)) return next(req);
  const toast = inject(ToastService);
  return next(req).pipe(
    tap({
      next: (e) => {
        if (e instanceof HttpResponse && req.method !== 'GET') toast.show(`${req.method} ${req.url} · ${e.status}`);
      },
      error: (e: HttpErrorResponse) =>
        toast.show(`${req.method} ${req.url} · ${e.status} : ${errorMessage(e)}`, true),
    }),
  );
};
