import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { Forecast, ForecastRequest } from '../models/forecast.model';

@Injectable({ providedIn: 'root' })
export class ForecastApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.api.forecast}/forecasts`;

  getAll(filters: { cityId?: string; date?: string }): Observable<Forecast[]> {
    return this.http.get<Forecast[]>(this.url, { params: filters });
  }
  getById(id: string): Observable<Forecast> { return this.http.get<Forecast>(`${this.url}/${id}`); }
  create(f: ForecastRequest): Observable<Forecast> { return this.http.post<Forecast>(this.url, f); }
  update(id: string, f: ForecastRequest): Observable<Forecast> { return this.http.put<Forecast>(`${this.url}/${id}`, f); }
  delete(id: string): Observable<void> { return this.http.delete<void>(`${this.url}/${id}`); }
}
