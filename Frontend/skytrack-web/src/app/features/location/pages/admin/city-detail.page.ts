import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { StatusChipComponent } from '../../../../shared/components/status-chip';
import { AlertApiService } from '../../../alert/data/alert-api.service';
import { Alert } from '../../../alert/models/alert.model';
import { EventApiService } from '../../../event/data/event-api.service';
import { SkyEvent, eventStatus } from '../../../event/models/event.model';
import { EventStatusComponent } from '../../../event/pages/admin/event-status';
import { ForecastApiService } from '../../../forecast/data/forecast-api.service';
import { Forecast } from '../../../forecast/models/forecast.model';
import { LocationApiService } from '../../data/location-api.service';
import { City } from '../../models/location.model';

/** Chaque bloc vient d'un service différent : si l'un est en panne, les autres restent affichés. */
interface Block<T> { items: T[]; loading: boolean; failed: boolean; }
const waiting = <T>(): Block<T> => ({ items: [], loading: true, failed: false });

@Component({
  selector: 'app-city-detail-page',
  imports: [DatePipe, DecimalPipe, RouterLink, EmptyStateComponent, EventStatusComponent, PageHeaderComponent, StatusChipComponent],
  templateUrl: './city-detail.page.html',
})
export class CityDetailPage {
  private readonly locationApi = inject(LocationApiService);
  private readonly forecastApi = inject(ForecastApiService);
  private readonly alertApi = inject(AlertApiService);
  private readonly eventApi = inject(EventApiService);
  private readonly id = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));

  protected readonly city = signal<City | null>(null);
  protected readonly failed = signal(false);
  protected readonly forecasts = signal(waiting<Forecast>());
  protected readonly alerts = signal(waiting<Alert>());
  protected readonly events = signal(waiting<SkyEvent>());

  constructor() {
    this.load();
  }

  protected load(): void {
    this.locationApi.getById(this.id).subscribe({
      next: (c) => { this.city.set(c); this.failed.set(false); this.loadBlocks(); },
      error: () => { this.city.set(null); this.failed.set(true); },
    });
  }

  private loadBlocks(): void {
    const cityId = String(this.id);
    const today = new Intl.DateTimeFormat('en-CA').format(); // AAAA-MM-JJ, date locale
    this.fill(this.forecasts, this.forecastApi.getAll({ cityId }), (l) =>
      l.filter((f) => f.date >= today).sort((a, b) => a.date.localeCompare(b.date)));
    this.fill(this.alerts, this.alertApi.getAll({ cityId }), (l) =>
      [...l].sort((a, b) => b.createdAt.localeCompare(a.createdAt)));
    this.fill(this.events, this.eventApi.getAll(this.id), (l) => l.filter((e) => eventStatus(e) !== 'past'));
  }

  private fill<T>(block: { set(value: Block<T>): void }, request: Observable<T[]>, prepare: (items: T[]) => T[]): void {
    request.subscribe({
      next: (items) => block.set({ items: prepare(items), loading: false, failed: false }),
      error: () => block.set({ items: [], loading: false, failed: true }),
    });
  }

  protected mapUrl(c: City): string {
    return `https://www.openstreetmap.org/?mlat=${c.latitude}&mlon=${c.longitude}#map=12/${c.latitude}/${c.longitude}`;
  }
}
