import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { Alert, AlertDetails, AlertRequest, Notification, NotifyUsersRequest, UnreadCount } from '../models/alert.model';

@Injectable({ providedIn: 'root' })
export class AlertApiService {
  private readonly http = inject(HttpClient);
  private readonly alerts = `${environment.api.alert}/alerts`;
  private readonly notifications = `${environment.api.alert}/notifications`;

  getAll(filters: { cityId?: string; severity?: string }): Observable<Alert[]> {
    return this.http.get<Alert[]>(this.alerts, { params: filters });
  }
  getById(id: string): Observable<Alert> { return this.http.get<Alert>(`${this.alerts}/${id}`); }
  getDetails(id: string): Observable<AlertDetails> { return this.http.get<AlertDetails>(`${this.alerts}/${id}/details`); }
  create(a: AlertRequest): Observable<Alert> { return this.http.post<Alert>(this.alerts, a); }
  update(id: string, a: AlertRequest): Observable<Alert> { return this.http.put<Alert>(`${this.alerts}/${id}`, a); }
  delete(id: string): Observable<void> { return this.http.delete<void>(`${this.alerts}/${id}`); }
  getAlertNotifications(id: string): Observable<Notification[]> {
    return this.http.get<Notification[]>(`${this.alerts}/${id}/notifications`);
  }
  notifyUsers(id: string, body: NotifyUsersRequest): Observable<Notification[]> {
    return this.http.post<Notification[]>(`${this.alerts}/${id}/notifications`, body);
  }

  getNotifications(filters: { userId?: string; read?: string }): Observable<Notification[]> {
    return this.http.get<Notification[]>(this.notifications, { params: filters });
  }
  getNotificationById(id: string): Observable<Notification> { return this.http.get<Notification>(`${this.notifications}/${id}`); }
  getUnreadCount(userId: string): Observable<UnreadCount> {
    return this.http.get<UnreadCount>(`${this.notifications}/unread-count`, { params: { userId } });
  }
  markAsRead(id: string): Observable<Notification> { return this.http.patch<Notification>(`${this.notifications}/${id}/read`, null); }
  markAllAsRead(userId: string): Observable<unknown> {
    return this.http.patch(`${this.notifications}/read-all`, null, { params: { userId } });
  }
  deleteNotification(id: string): Observable<void> { return this.http.delete<void>(`${this.notifications}/${id}`); }
}
