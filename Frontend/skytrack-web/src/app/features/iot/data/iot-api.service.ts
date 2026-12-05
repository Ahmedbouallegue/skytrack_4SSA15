import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { MeasurementRequest, SensorMeasurement, Station } from '../models/iot.model';

@Injectable({ providedIn: 'root' })
export class IotApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.api.iot}/stations`;

  getAll(): Observable<Station[]> { return this.http.get<Station[]>(this.url); }
  getById(id: string): Observable<Station> { return this.http.get<Station>(`${this.url}/${id}`); }
  create(s: Station): Observable<Station> { return this.http.post<Station>(this.url, s); }
  addMeasurement(id: string, m: MeasurementRequest): Observable<SensorMeasurement> {
    return this.http.post<SensorMeasurement>(`${this.url}/${id}/measurements`, m);
  }
  getMeasurements(id: string, range: { from?: string; to?: string }): Observable<SensorMeasurement[]> {
    return this.http.get<SensorMeasurement[]>(`${this.url}/${id}/measurements`, { params: range });
  }
}
