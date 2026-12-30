import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { City, CityRequest, Region, RegionRequest } from '../models/location.model';

@Injectable({ providedIn: 'root' })
export class LocationApiService {
  private readonly http = inject(HttpClient);
  private readonly regions = `${environment.api.location}/regions`;
  private readonly cities = `${environment.api.location}/cities`;

  getRegions(country = ''): Observable<Region[]> {
    return this.http.get<Region[]>(this.regions, { params: country ? { country } : {} });
  }
  getRegionById(id: number): Observable<Region> { return this.http.get<Region>(`${this.regions}/${id}`); }
  getCitiesByRegion(id: number): Observable<City[]> { return this.http.get<City[]>(`${this.regions}/${id}/cities`); }
  createRegion(r: RegionRequest): Observable<Region> { return this.http.post<Region>(this.regions, r); }
  updateRegion(id: number, r: RegionRequest): Observable<Region> { return this.http.put<Region>(`${this.regions}/${id}`, r); }
  deleteRegion(id: number): Observable<void> { return this.http.delete<void>(`${this.regions}/${id}`); }

  getAll(filters: { regionId?: number; name?: string } = {}): Observable<City[]> {
    return this.http.get<City[]>(this.cities, { params: filters });
  }
  getById(id: number): Observable<City> { return this.http.get<City>(`${this.cities}/${id}`); }
  create(c: CityRequest): Observable<City> { return this.http.post<City>(this.cities, c); }
  update(id: number, c: CityRequest): Observable<City> { return this.http.put<City>(`${this.cities}/${id}`, c); }
  delete(id: number): Observable<void> { return this.http.delete<void>(`${this.cities}/${id}`); }
}
