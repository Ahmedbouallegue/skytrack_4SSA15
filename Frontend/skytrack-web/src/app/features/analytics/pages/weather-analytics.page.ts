import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { ChartComponent } from '../../../shared/components/chart';
import { PageHeaderComponent } from '../../../shared/components/page-header';
import { WeatherAnalyticsApi, WeatherStation, WeatherSummary } from '../data/weather-analytics.service';

const localTime = (date: Date) =>
  new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);

@Component({
  imports: [FormsModule, DatePipe, DecimalPipe, ChartComponent, PageHeaderComponent],
  templateUrl: './weather-analytics.page.html',
})
export class WeatherAnalyticsPage {
  private readonly api = inject(WeatherAnalyticsApi);
  private readonly destroy = inject(DestroyRef);
  protected readonly auth = inject(AuthService);
  private summaryRequest?: Subscription;
  private ingestionRequest?: Subscription;
  protected readonly stations = signal<WeatherStation[]>([]);
  protected readonly summary = signal<WeatherSummary | null>(null);
  protected readonly busy = signal(false);
  protected readonly loadingStations = signal(false);
  protected readonly stationError = signal('');
  protected readonly queryError = signal('');
  protected readonly ingestionError = signal(false);
  protected readonly ingestion = signal<{ processedMeasurements: number; latestMeasurementAt: string | null } | null>(null);
  protected readonly labels = computed(() => this.summary()?.points.map(point =>
    new Date(point.timestamp).toLocaleString('fr', { dateStyle: 'short', timeStyle: 'short' })) ?? []);
  protected readonly temperatures = computed(() => this.summary()?.points.map(point => point.temperature) ?? []);
  protected readonly humidities = computed(() => this.summary()?.points.map(point => point.humidity) ?? []);
  protected station = '';
  protected from = localTime(new Date(Date.now() - 86_400_000));
  protected to = localTime(new Date(Date.now() + 60_000));

  constructor() { this.loadStations(); }

  protected loadStations(): void {
    if (this.loadingStations()) return;
    this.loadingStations.set(true);
    this.stationError.set('');
    this.api.stations().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: stations => {
        this.loadingStations.set(false);
        this.stations.set(stations);
        if (!stations.some(station => this.station === station.id)) this.station = stations[0]?.id ?? '';
        this.refresh();
      },
      error: () => {
        this.stationError.set('Impossible de charger les stations. Réessayez dans quelques instants.');
        this.loadingStations.set(false);
      },
    });
  }

  protected refresh(): void {
    this.summaryRequest?.unsubscribe();
    this.ingestionRequest?.unsubscribe();
    this.summary.set(null);
    this.ingestion.set(null);
    this.ingestionError.set(false);
    this.queryError.set('');
    this.busy.set(false);
    if (!this.station) return;
    const from = new Date(this.from);
    const to = new Date(this.to);
    const duration = to.getTime() - from.getTime();
    if (!Number.isFinite(duration) || duration <= 0 || duration > 31 * 86_400_000) {
      this.queryError.set('Choisissez une période positive de 31 jours au maximum.');
      return;
    }

    this.busy.set(true);
    this.summaryRequest = this.api.summary(this.station, from.toISOString(), to.toISOString())
      .pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: summary => { this.summary.set(summary); this.busy.set(false); },
        error: (error: HttpErrorResponse) => {
          this.queryError.set(error.status === 404 ? 'Cette station est introuvable.' :
            error.status === 502 || error.status === 503 ? 'Les mesures de la station sont momentanément indisponibles.' :
            'Impossible de charger les statistiques.');
          this.busy.set(false);
        },
      });
    if (this.auth.isAdmin()) {
      this.ingestionRequest = this.api.ingestion(this.station).pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: result => this.ingestion.set(result),
        error: () => this.ingestionError.set(true),
      });
    }
  }
}
