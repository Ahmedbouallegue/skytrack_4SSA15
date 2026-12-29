import { AuthService } from '../../../../core/auth/auth.service';
import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { StatusChipComponent } from '../../../../shared/components/status-chip';
import { LocationApiService } from '../../../location/data/location-api.service';
import { City } from '../../../location/models/location.model';
import { AlertApiService } from '../../data/alert-api.service';
import { Alert, AlertDetails, AlertRequest, Notification, Severity, parseIds } from '../../models/alert.model';

@Component({
  selector: 'app-alert-list-page',
  imports: [DatePipe, ReactiveFormsModule, EmptyStateComponent, ModalComponent, PageHeaderComponent, StatusChipComponent],
  templateUrl: './alert-list.page.html',
})
export class AlertListPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(AlertApiService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly severities: { value: Severity; label: string }[] = [
    { value: 'LOW', label: 'Faible' }, { value: 'MEDIUM', label: 'Vigilance' },
    { value: 'HIGH', label: 'Sévère' }, { value: 'CRITICAL', label: 'Critique' },
  ];
  protected readonly cities = signal<City[]>([]);
  private readonly names = computed(() => new Map(this.cities().map((c) => [c.id, c.name])));
  protected readonly alerts = signal<Alert[]>([]);
  protected readonly alertsFailed = signal(false);
  protected readonly details = signal<AlertDetails | null>(null);
  protected readonly sent = signal<Notification[]>([]);
  protected readonly notifications = signal<Notification[]>([]);
  protected readonly notificationsFailed = signal(false);
  protected readonly opened = signal<Notification | null>(null);
  protected readonly unread = signal<number | null>(null);
  protected readonly userId = signal('');
  protected readonly editId = signal<string | null>(null);
  private toDelete = { kind: 'alert' as 'alert' | 'notification', id: '' };
  protected cityId = '';
  protected severity = '';
  protected read = '';

  protected readonly form = this.fb.group({
    cityId: null as number | null, type: '', severity: 'MEDIUM' as Severity, userIds: '', message: '',
  });
  protected readonly notifyForm = this.fb.group({ userIds: '', message: '' });

  constructor() {
    inject(LocationApiService).getAll().subscribe({ next: (c) => this.cities.set(c), error: () => this.cities.set([]) });
    this.loadAlerts();
    this.loadNotifications();
  }

  protected cityName(id: number): string { return this.names().get(id) ?? 'Ville inconnue'; }

  protected loadAlerts(): void {
    this.api.getAll({ ...(this.cityId && { cityId: this.cityId }), ...(this.severity && { severity: this.severity }) }).subscribe({
      next: (l) => { this.alerts.set(l); this.alertsFailed.set(false); },
      error: () => { this.alerts.set([]); this.alertsFailed.set(true); },
    });
  }
  protected loadNotifications(): void {
    if (!this.auth.isAdmin()) return;
    const userId = this.userId();
    this.api.getNotifications({ ...(userId && { userId }), ...(this.read && { read: this.read }) }).subscribe({
      next: (l) => { this.notifications.set(l); this.notificationsFailed.set(false); },
      error: () => { this.notifications.set([]); this.notificationsFailed.set(true); },
    });
    this.unread.set(null);
    if (userId) this.api.getUnreadCount(userId).subscribe({ next: (c) => this.unread.set(c.unread), error: () => this.unread.set(null) });
  }
  protected refresh(): void {
    this.loadAlerts();
    this.loadNotifications();
    const d = this.details();
    if (d) this.showDetails(d.alert.id);
  }

  protected showDetails(id: string): void {
    forkJoin([this.api.getDetails(id), this.api.getAlertNotifications(id)]).subscribe({
      next: ([d, n]) => { this.details.set(d); this.sent.set(n); },
      error: () => this.details.set(null),
    });
  }
  protected openForm(modal: ModalComponent, id?: string): void {
    this.editId.set(id ?? null);
    this.form.reset();
    if (id === undefined) return modal.open();
    this.api.getById(id).subscribe({ next: (a) => { this.form.patchValue(a); modal.open(); }, error: () => this.loadAlerts() });
  }
  protected openNotify(modal: ModalComponent): void {
    this.notifyForm.reset();
    modal.open();
  }
  protected askDelete(modal: ModalComponent, kind: 'alert' | 'notification', id: string): void {
    this.toDelete = { kind, id };
    modal.open();
  }
  protected deleted(): void {
    if (this.details()?.alert.id === this.toDelete.id) this.details.set(null);
    this.opened.set(null);
    this.refresh();
  }

  protected openNotification(id: string): void {
    this.api.getNotificationById(id).subscribe({ next: (n) => this.opened.set(n), error: () => this.loadNotifications() });
  }
  protected markRead(id: string): void {
    this.api.markAsRead(id).subscribe({ next: () => this.refresh(), error: () => this.refresh() });
  }
  protected markAll(): void {
    this.api.markAllAsRead(this.userId()).subscribe({ next: () => this.refresh(), error: () => this.refresh() });
  }

  protected readonly save = () => {
    const id = this.editId(), v = this.form.getRawValue();
    const body = { ...v, userIds: parseIds(v.userIds), message: v.message || null } as AlertRequest;
    return id === null ? this.api.create(body) : this.api.update(id, body);
  };
  protected readonly notify = () => {
    const v = this.notifyForm.getRawValue();
    return this.api.notifyUsers(this.details()!.alert.id, { userIds: parseIds(v.userIds), message: v.message || null });
  };
  protected readonly confirmDelete = () =>
    this.toDelete.kind === 'alert' ? this.api.delete(this.toDelete.id) : this.api.deleteNotification(this.toDelete.id);
}
