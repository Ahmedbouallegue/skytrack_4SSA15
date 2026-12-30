import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { environment } from '../../../../environments/environment';

export interface WeatherStation { id: string; name: string; }
export interface WeatherPoint { timestamp: string; temperature: number; humidity: number; }
export interface WeatherSummary {
  station: WeatherStation;
  from: string;
  to: string;
  temperatureUnit: 'CELSIUS' | 'FAHRENHEIT';
  measurementCount: number;
  averageTemperature: number | null;
  minimumTemperature: number | null;
  maximumTemperature: number | null;
  averageHumidity: number | null;
  totalRainfall: number | null;
  points: WeatherPoint[];
}

@Injectable({ providedIn: 'root' })
export class WeatherAnalyticsApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.api.analytics}/analytics/stations`;

  stations() { return this.http.get<WeatherStation[]>(this.url); }
  summary(id: string, from: string, to: string) {
    return this.http.get<WeatherSummary>(`${this.url}/${encodeURIComponent(id)}/summary`, { params: { from, to } });
  }
  ingestion(id: string) {
    return this.http.get<{ processedMeasurements: number; latestMeasurementAt: string | null }>(
      `${this.url}/${encodeURIComponent(id)}/ingestion`,
    );
  }
}
