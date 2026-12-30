import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../../../core/auth/auth.service';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { UserApiService, UserProfile } from '../../../users/user-api.service';
import { EventApiService } from '../../data/event-api.service';
import { EventDetails, Registration, eventStatus, fillRate } from '../../models/event.model';
import { EventStatusComponent } from './event-status';

@Component({
  selector: 'app-event-detail-page',
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, RouterLink, EmptyStateComponent, EventStatusComponent, ModalComponent, PageHeaderComponent],
  templateUrl: './event-detail.page.html',
})
export class EventDetailPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(EventApiService);
  private readonly userApi = inject(UserApiService);
  private readonly id = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));

  protected readonly details = signal<EventDetails | null>(null);
  protected readonly failed = signal(false);
  protected readonly registrations = signal<Registration[]>([]);
  protected readonly regsFailed = signal(false);
  protected readonly users = signal<UserProfile[]>([]);
  /** null tant que l'on ne sait pas si l'utilisateur connecté est inscrit. */
  protected readonly registered = signal<boolean | null>(null);
  protected readonly busy = signal(false);
  protected readonly toCancel = signal<Registration | null>(null);
  protected readonly participant = new FormControl<number | null>(null);

  protected readonly fill = fillRate;
  protected readonly status = computed(() => { const d = this.details(); return d ? eventStatus(d.event) : null; });
  private readonly userById = computed(() => new Map(this.users().map((u) => [u.id, u])));
  protected readonly candidates = computed(() => {
    const taken = new Set(this.registrations().map((r) => r.userId));
    return this.users().filter((u) => u.active && !taken.has(u.id));
  });

  constructor() {
    this.load();
    if (this.auth.isAdmin()) this.userApi.list().subscribe({ next: (u) => this.users.set(u), error: () => this.users.set([]) });
  }

  protected load(): void {
    this.api.getDetails(this.id).subscribe({
      next: (d) => { this.details.set(d); this.failed.set(false); },
      error: () => { this.details.set(null); this.failed.set(true); },
    });
    this.api.getMine().subscribe({
      next: (l) => this.registered.set(l.some((r) => r.eventId === this.id)),
      error: () => this.registered.set(null),
    });
    if (!this.auth.isAdmin()) return;
    this.api.getRegistrations(this.id).subscribe({
      next: (r) => { this.registrations.set(r); this.regsFailed.set(false); },
      error: () => { this.registrations.set([]); this.regsFailed.set(true); },
    });
  }

  protected userName(id: number): string {
    const u = this.userById().get(id);
    return u ? `${u.firstName} ${u.lastName}` : `Utilisateur n° ${id}`;
  }

  protected toggleMine(): void {
    if (this.busy()) return;
    this.busy.set(true);
    const done = () => { this.busy.set(false); this.load(); };
    if (this.registered()) this.api.cancelMine(this.id).subscribe({ next: done, error: done });
    else this.api.registerMe(this.id).subscribe({ next: done, error: done });
  }

  protected addParticipant(): void {
    const userId = this.participant.value;
    if (userId === null || this.busy()) return;
    this.busy.set(true);
    const done = () => { this.busy.set(false); this.participant.reset(); this.load(); };
    this.api.register(this.id, userId).subscribe({ next: done, error: done });
  }

  protected askCancel(modal: ModalComponent, r: Registration): void {
    this.toCancel.set(r);
    modal.open();
  }
  protected readonly confirmCancel = () => this.api.cancel(this.id, this.toCancel()!.id);
}
