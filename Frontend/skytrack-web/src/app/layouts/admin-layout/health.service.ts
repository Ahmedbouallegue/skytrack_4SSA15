import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, of } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface Health { status: string; components?: Record<string, { status: string }>; }

@Injectable({ providedIn: 'root' })
export class HealthService {
  private readonly http = inject(HttpClient);

  /** Actuator répond 503 avec un corps JSON quand le service est DOWN. */
  get(service: string): Observable<Health> {
    return this.http.get<Health>(`${environment.health}/${service}`).pipe(
      catchError((e: HttpErrorResponse) => of(e.error?.status === 'DOWN' ? (e.error as Health) : { status: 'INJOIGNABLE' })),
    );
  }
}
