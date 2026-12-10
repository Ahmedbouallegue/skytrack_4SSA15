import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { EventApiService } from '../../data/event-api.service';
import { Event, Registration } from '../../models/event.model';

@Component({
  selector: 'app-event-detail-page',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, EmptyStateComponent, ModalComponent],
  templateUrl: './event-detail.page.html',
})
export class EventDetailPage {
  private readonly api = inject(EventApiService);
  protected readonly id = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));

  protected readonly event = signal<Event | null>(null);
  protected readonly registrations = signal<Registration[]>([]);
  protected readonly failed = signal(false);
  protected readonly regsFailed = signal(false);
  protected readonly submitted = signal(false);
  protected readonly toCancel = signal<Registration | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    userId: [null as number | null, [Validators.required, Validators.min(1)]],
  });

  protected readonly fill = computed(() => {
    const e = this.event();
    return e && e.capacity > 0 ? Math.min(100, Math.round((e.registeredCount / e.capacity) * 100)) : 0;
  });
  protected readonly full = computed(() => (this.event()?.remainingPlaces ?? 1) <= 0);
  protected readonly past = computed(() => { const e = this.event(); return !!e && Date.parse(e.startDate) < Date.now(); });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.api.getById(this.id).subscribe({
      next: (e) => { this.event.set(e); this.failed.set(false); },
      error: () => { this.event.set(null); this.failed.set(true); },
    });
    this.api.getRegistrations(this.id).subscribe({
      next: (r) => { this.registrations.set(r); this.regsFailed.set(false); },
      error: () => { this.registrations.set([]); this.regsFailed.set(true); },
    });
  }

  /** 409 if the user is already registered or the event is full: the interceptor shows the server message. */
  protected register(): void {
    this.submitted.set(true);
    if (this.form.invalid) return;
    this.api.register(this.id, { userId: Number(this.form.getRawValue().userId) }).subscribe({
      next: () => { this.form.reset(); this.submitted.set(false); this.load(); },
      error: () => this.load(),
    });
  }

  protected askCancel(modal: ModalComponent, r: Registration): void {
    this.toCancel.set(r);
    modal.open();
  }
  protected readonly confirmCancel = () => this.api.cancelRegistration(this.id, this.toCancel()!.id);
}
