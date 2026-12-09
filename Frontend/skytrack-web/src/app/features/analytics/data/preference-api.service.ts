import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { PreferenceRequest, UserPreference } from '../models/preference.model';

@Injectable({ providedIn: 'root' })
export class PreferenceApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.api.analytics}/preferences`;

  getById(userId: string): Observable<UserPreference> {
    return this.http.get<UserPreference>(`${this.url}/${encodeURIComponent(userId)}`);
  }
  create(p: PreferenceRequest): Observable<UserPreference> { return this.http.post<UserPreference>(this.url, p); }
  update(userId: string, p: PreferenceRequest): Observable<UserPreference> {
    return this.http.put<UserPreference>(`${this.url}/${encodeURIComponent(userId)}`, p);
  }
}
