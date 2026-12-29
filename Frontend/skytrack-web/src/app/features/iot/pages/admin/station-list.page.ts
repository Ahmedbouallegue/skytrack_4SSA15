import { AuthService } from '../../../../core/auth/auth.service';
import { DatePipe, DecimalPipe, formatDate } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { ChartComponent } from '../../../../shared/components/chart';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { IotApiService } from '../../data/iot-api.service';
import { MeasurementRequest, SensorMeasurement, Station } from '../../models/iot.model';

@Component({
  selector: 'app-station-list-page',
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, ChartComponent, EmptyStateComponent, ModalComponent, PageHeaderComponent],
  templateUrl: './station-list.page.html',
})
export class StationListPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(IotApiService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly stations = signal<Station[]>([]);
  protected readonly stationsFailed = signal(false);
  protected readonly selected = signal<Station | null>(null);
  protected readonly points = signal<SensorMeasurement[]>([]);
  protected readonly pointsFailed = signal(false);
  protected readonly labels = computed(() => this.points().map((p) => (p.timestamp ? formatDate(p.timestamp, 'd MMM HH:mm', 'fr') : '—')));
  protected readonly temperatures = computed(() => this.points().map((p) => p.temperature));
  protected readonly humidities = computed(() => this.points().map((p) => p.humidity));
  protected readonly rainfalls = computed(() => this.points().map((p) => p.rainfall));
  protected from = '';
  protected to = '';

  protected readonly stationForm = this.fb.group({ id: '', name: '' });
  protected readonly measureForm = this.fb.group({
    timestamp: '', temperature: null as number | null, humidity: null as number | null, rainfall: null as number | null,
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.api.getAll().subscribe({
      next: (s) => { this.stations.set(s); this.stationsFailed.set(false); },
      error: () => { this.stations.set([]); this.stationsFailed.set(true); },
    });
    this.loadPoints();
  }
  protected select(id: string): void {
    this.api.getById(id).subscribe({ next: (s) => { this.selected.set(s); this.loadPoints(); }, error: () => this.load() });
  }
  protected loadPoints(): void {
    const station = this.selected();
    if (!station) return;
    const iso = (v: string) => new Date(v).toISOString();
    this.api.getMeasurements(station.id, { ...(this.from && { from: iso(this.from) }), ...(this.to && { to: iso(this.to) }) }).subscribe({
      next: (p) => { this.points.set(p); this.pointsFailed.set(false); },
      error: () => { this.points.set([]); this.pointsFailed.set(true); },
    });
  }

  protected openStation(modal: ModalComponent): void {
    this.stationForm.reset();
    modal.open();
  }
  protected openMeasure(modal: ModalComponent): void {
    this.measureForm.reset();
    modal.open();
  }

  protected readonly saveStation = () => this.api.create(this.stationForm.getRawValue());
  protected readonly saveMeasure = () => {
    const v = this.measureForm.getRawValue();
    const timestamp = v.timestamp ? new Date(v.timestamp).toISOString() : null;
    return this.api.addMeasurement(this.selected()!.id, { ...v, timestamp } as MeasurementRequest);
  };
}
