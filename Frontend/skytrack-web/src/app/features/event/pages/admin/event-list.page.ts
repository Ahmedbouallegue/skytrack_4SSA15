import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { EventApiService } from '../../data/event-api.service';
import { Event, EventRequest } from '../../models/event.model';

@Component({
  selector: 'app-event-list-page',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, EmptyStateComponent, ModalComponent, PageHeaderComponent],
  templateUrl: './event-list.page.html',
})
export class EventListPage {
  private readonly api = inject(EventApiService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly events = signal<Event[]>([]);
  protected readonly failed = signal(false);
  protected readonly query = signal('');
  protected readonly city = signal<number | null>(null);
  protected readonly editing = signal<Event | null>(null);
  protected readonly toDelete = signal<Event | null>(null);

  protected readonly form = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    description: ['', Validators.maxLength(1000)],
    cityId: [null as number | null, [Validators.required, Validators.min(1)]],
    organizerId: [null as number | null, [Validators.required, Validators.min(1)]],
    startDate: ['', Validators.required],
    capacity: [null as number | null, [Validators.required, Validators.min(1)]],
  });

  protected readonly cityIds = computed(() => [...new Set(this.events().map((e) => e.cityId))].sort((a, b) => a - b));
  protected readonly filtered = computed(() => {
    const q = this.query().trim().toLowerCase(), city = this.city();
    return this.events().filter((e) => (city === null || e.cityId === city)
      && (!q || e.name.toLowerCase().includes(q) || (e.description ?? '').toLowerCase().includes(q)));
  });
  protected readonly stats = computed(() => {
    const list = this.events(), now = Date.now();
    return [
      { label: 'Événements', icon: 'bi-calendar-event', value: list.length, foot: 'au total' },
      { label: 'À venir', icon: 'bi-calendar-check', value: list.filter((e) => Date.parse(e.startDate) >= now).length, foot: 'date future' },
      { label: 'Inscriptions', icon: 'bi-people', value: list.reduce((s, e) => s + e.registeredCount, 0), foot: 'tous événements' },
      { label: 'Complets', icon: 'bi-door-closed', value: list.filter((e) => e.remainingPlaces <= 0).length, foot: 'plus de place' },
    ];
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.api.getAll().subscribe({
      next: (l) => { this.events.set(l); this.failed.set(false); },
      error: () => { this.events.set([]); this.failed.set(true); },
    });
  }

  protected fill(e: Event): number {
    return e.capacity > 0 ? Math.min(100, Math.round((e.registeredCount / e.capacity) * 100)) : 0;
  }
  protected isPast(e: Event): boolean {
    return Date.parse(e.startDate) < Date.now();
  }

  protected open(modal: ModalComponent, e?: Event): void {
    this.editing.set(e ?? null);
    this.form.reset(e ? { ...e, description: e.description ?? '', startDate: e.startDate.slice(0, 16) } : {});
    modal.open();
  }
  protected askDelete(modal: ModalComponent, e: Event): void {
    this.toDelete.set(e);
    modal.open();
  }

  protected readonly save = () => {
    const v = this.form.getRawValue(), id = this.editing()?.id;
    const body: EventRequest = {
      name: v.name.trim(),
      description: v.description.trim() || null,
      cityId: Number(v.cityId),
      organizerId: Number(v.organizerId),
      startDate: v.startDate.length === 16 ? `${v.startDate}:00` : v.startDate, // datetime-local has no seconds
      capacity: Number(v.capacity),
    };
    return id === undefined ? this.api.create(body) : this.api.update(id, body);
  };
  protected readonly confirmDelete = () => this.api.delete(this.toDelete()!.id);
}
