import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { EventDetails, EventRequest, Registration, SkyEvent } from '../models/event.model';

@Injectable({ providedIn: 'root' })
export class EventApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.api.event}/events`;

  getAll(cityId?: number): Observable<SkyEvent[]> {
    return this.http.get<SkyEvent[]>(this.url, { params: cityId === undefined ? {} : { cityId } });
  }
  getDetails(id: number): Observable<EventDetails> { return this.http.get<EventDetails>(`${this.url}/${id}/details`); }
  create(body: EventRequest): Observable<SkyEvent> { return this.http.post<SkyEvent>(this.url, body); }
  update(id: number, body: EventRequest): Observable<SkyEvent> { return this.http.put<SkyEvent>(`${this.url}/${id}`, body); }
  delete(id: number): Observable<void> { return this.http.delete<void>(`${this.url}/${id}`); }

  /** Inscriptions de l'utilisateur connecté : le serveur déduit son identité du jeton. */
  getMine(): Observable<Registration[]> { return this.http.get<Registration[]>(`${this.url}/registrations/me`); }
  registerMe(eventId: number): Observable<Registration> {
    return this.http.post<Registration>(`${this.url}/${eventId}/registrations/me`, null);
  }
  cancelMine(eventId: number): Observable<void> { return this.http.delete<void>(`${this.url}/${eventId}/registrations/me`); }

  /** Réservé aux administrateurs. */
  getRegistrations(eventId: number): Observable<Registration[]> {
    return this.http.get<Registration[]>(`${this.url}/${eventId}/registrations`);
  }
  register(eventId: number, userId: number): Observable<Registration> {
    return this.http.post<Registration>(`${this.url}/${eventId}/registrations`, { userId });
  }
  cancel(eventId: number, registrationId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${eventId}/registrations/${registrationId}`);
  }
}
