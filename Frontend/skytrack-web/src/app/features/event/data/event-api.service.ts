import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { Event, EventRequest, Registration, RegistrationRequest } from '../models/event.model';

@Injectable({ providedIn: 'root' })
export class EventApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.api.event}/events`;

  getAll(filter: { cityId?: number; organizerId?: number } = {}): Observable<Event[]> {
    return this.http.get<Event[]>(this.url, { params: new HttpParams({ fromObject: filter }) });
  }
  getById(id: number): Observable<Event> {
    return this.http.get<Event>(`${this.url}/${id}`);
  }
  create(body: EventRequest): Observable<Event> {
    return this.http.post<Event>(this.url, body);
  }
  update(id: number, body: EventRequest): Observable<Event> {
    return this.http.put<Event>(`${this.url}/${id}`, body);
  }
  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }

  getRegistrations(eventId: number): Observable<Registration[]> {
    return this.http.get<Registration[]>(`${this.url}/${eventId}/registrations`);
  }
  getRegistrationsByUser(userId: number): Observable<Registration[]> {
    return this.http.get<Registration[]>(`${this.url}/registrations/user/${userId}`);
  }
  register(eventId: number, body: RegistrationRequest): Observable<Registration> {
    return this.http.post<Registration>(`${this.url}/${eventId}/registrations`, body);
  }
  cancelRegistration(eventId: number, registrationId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${eventId}/registrations/${registrationId}`);
  }
}
