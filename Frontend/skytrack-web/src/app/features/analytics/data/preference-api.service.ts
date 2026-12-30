import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { PersonalPreferenceRequest, PreferenceRequest, UserPreference } from '../models/preference.model';
import { EXPECTED_NOT_FOUND } from '../../../core/http-error.interceptor';

@Injectable({ providedIn: 'root' })
export class PreferenceApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.api.analytics}/preferences`;

  getMine(): Observable<UserPreference> {
    return this.http.get<UserPreference>(`${this.url}/me`, {
      context: new HttpContext().set(EXPECTED_NOT_FOUND, true),
    });
  }
  createMine(fields: PersonalPreferenceRequest): Observable<UserPreference> {
    return this.http.post<UserPreference>(`${this.url}/me`, fields);
  }
  updateMine(fields: PersonalPreferenceRequest): Observable<UserPreference> {
    return this.http.put<UserPreference>(`${this.url}/me`, fields);
  }
  deleteMine(): Observable<void> { return this.http.delete<void>(`${this.url}/me`); }

  getAll(): Observable<UserPreference[]> {
    return this.http.get<UserPreference[]>(this.url);
  }

  getById(userId: string): Observable<UserPreference> {
    return this.http.get<UserPreference>(
      `${this.url}/${encodeURIComponent(userId)}`
    );
  }

  create(p: PreferenceRequest): Observable<UserPreference> {
    return this.http.post<UserPreference>(this.url, p);
  }

  update(userId: string, p: PreferenceRequest): Observable<UserPreference> {
    return this.http.put<UserPreference>(
      `${this.url}/${encodeURIComponent(userId)}`, p
    );
  }

  delete(userId: string): Observable<void> {
    return this.http.delete<void>(
      `${this.url}/${encodeURIComponent(userId)}`
    );
  }
}
