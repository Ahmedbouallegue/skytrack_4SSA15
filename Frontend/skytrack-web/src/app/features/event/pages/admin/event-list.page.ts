import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../../core/auth/auth.service';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { LocationApiService } from '../../../location/data/location-api.service';
import { City } from '../../../location/models/location.model';
import { UserApiService, UserProfile } from '../../../users/user-api.service';
import { EventApiService } from '../../data/event-api.service';
import { EventRequest, SkyEvent, eventStatus, fillRate } from '../../models/event.model';
import { EventStatusComponent } from './event-status';

@Component({
  selector: 'app-event-list-page',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, EmptyStateComponent, EventStatusComponent, ModalComponent, PageHeaderComponent],
  templateUrl: './event-list.page.html',
})
export class EventListPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(EventApiService);
  private readonly locationApi = inject(LocationApiService);
  private readonly userApi = inject(UserApiService);

  protected readonly events = signal<SkyEvent[]>([]);
  protected readonly cities = signal<City[]>([]);
  protected readonly users = signal<UserProfile[]>([]);
  protected readonly mine = signal<ReadonlySet<number>>(new Set());
  protected readonly mineKnown = signal(false);
  protected readonly loading = signal(true);
  protected readonly failed = signal(false);
  protected readonly busy = signal(false);
  protected readonly query = signal('');
  protected readonly city = signal<number | null>(null);
  protected readonly show = signal('all');
  protected readonly editing = signal<SkyEvent | null>(null);
  protected readonly toDelete = signal<SkyEvent | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, Validators.maxLength(150), Validators.pattern(/\S/)]],
    description: ['', Validators.maxLength(1000)],
    cityId: [null as number | null, Validators.required],
    organizerId: [null as number | null, Validators.required],
    startDate: ['', Validators.required],
    capacity: [null as number | null, [Validators.required, Validators.min(1), Validators.max(2147483647), Validators.pattern(/^\d+$/)]],
  });

  private readonly cityNames = computed(() => new Map(this.cities().map((c) => [c.id, c.name])));
  private readonly userNames = computed(() => new Map(this.users().map((u) => [u.id, `${u.firstName} ${u.lastName}`])));
  /** Seul un utilisateur actif peut être organisateur ; on garde l'actuel visible pendant une modification. */
  protected readonly organizers = computed(() => this.users().filter((u) => u.active || u.id === this.editing()?.organizerId));
  protected readonly filtered = computed(() => {
    const q = this.query().trim().toLowerCase(), city = this.city(), show = this.show(), mine = this.mine();
    return this.events().filter((e) => (city === null || e.cityId === city)
      && (show === 'all' || (show === 'mine' ? mine.has(e.id) : eventStatus(e) === show))
      && (!q || e.name.toLowerCase().includes(q) || (e.description ?? '').toLowerCase().includes(q)));
  });
  protected readonly stats = computed(() => {
    const list = this.events();
    return [
      { label: 'Événements', icon: 'bi-calendar-event', value: list.length, foot: 'au total' },
      { label: 'À venir', icon: 'bi-calendar-check', value: list.filter((e) => eventStatus(e) !== 'past').length, foot: 'date future' },
      { label: 'Complets', icon: 'bi-door-closed', value: list.filter((e) => eventStatus(e) === 'full').length, foot: 'plus de place' },
      { label: 'Mes inscriptions', icon: 'bi-person-check', value: this.mineKnown() ? this.mine().size : '–', foot: 'à mon nom' },
    ];
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loadEvents();
    this.locationApi.getAll().subscribe({ next: (c) => this.cities.set(c), error: () => this.cities.set([]) });
    if (this.auth.isAdmin()) {
      this.userApi.list().subscribe({ next: (u) => this.users.set(u), error: () => this.users.set([]) });
    }
  }
  protected loadEvents(): void {
    this.api.getAll().subscribe({
      next: (l) => { this.events.set(l); this.failed.set(false); this.loading.set(false); },
      error: () => { this.events.set([]); this.failed.set(true); this.loading.set(false); },
    });
    this.api.getMine().subscribe({
      next: (l) => { this.mine.set(new Set(l.map((r) => r.eventId))); this.mineKnown.set(true); },
      error: () => { this.mine.set(new Set()); this.mineKnown.set(false); },
    });
  }

  protected readonly fill = fillRate;
  protected readonly status = eventStatus;
  protected cityName(id: number): string { return this.cityNames().get(id) ?? `Ville n° ${id}`; }
  protected userName(id: number): string { return this.userNames().get(id) ?? `Utilisateur n° ${id}`; }

  protected toggle(e: SkyEvent): void {
    if (this.busy()) return;
    this.busy.set(true);
    const done = () => { this.busy.set(false); this.loadEvents(); };
    if (this.mine().has(e.id)) this.api.cancelMine(e.id).subscribe({ next: done, error: done });
    else this.api.registerMe(e.id).subscribe({ next: done, error: done });
  }

  protected open(modal: ModalComponent, e?: SkyEvent): void {
    this.editing.set(e ?? null);
    this.form.reset(e ? { ...e, description: e.description ?? '', startDate: e.startDate.slice(0, 16) } : {});
    modal.open();
  }
  protected askDelete(modal: ModalComponent, e: SkyEvent): void {
    this.toDelete.set(e);
    modal.open();
  }

  protected readonly save = () => {
    const v = this.form.getRawValue(), current = this.editing();
    const body: EventRequest = {
      name: v.name.trim(),
      description: v.description.trim() || null,
      cityId: v.cityId!,
      organizerId: v.organizerId!,
      // Une date non modifiée repart telle quelle : le serveur refuse seulement une nouvelle date passée.
      startDate: current && v.startDate === current.startDate.slice(0, 16) ? current.startDate : v.startDate,
      capacity: Number(v.capacity),
    };
    return current ? this.api.update(current.id, body) : this.api.create(body);
  };
  protected readonly confirmDelete = () => this.api.delete(this.toDelete()!.id);
}
