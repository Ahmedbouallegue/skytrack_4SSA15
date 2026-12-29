import { AuthService } from '../../../../core/auth/auth.service';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { LocationApiService } from '../../../location/data/location-api.service';
import { City } from '../../../location/models/location.model';
import { ForecastApiService } from '../../data/forecast-api.service';
import { Forecast, ForecastRequest } from '../../models/forecast.model';

@Component({
  selector: 'app-forecast-list-page',
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, EmptyStateComponent, ModalComponent, PageHeaderComponent],
  templateUrl: './forecast-list.page.html',
})
export class ForecastListPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ForecastApiService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly cities = signal<City[]>([]);
  private readonly names = computed(() => new Map(this.cities().map((c) => [c.id, c.name])));
  protected readonly list = signal<Forecast[]>([]);
  protected readonly failed = signal(false);
  protected readonly editId = signal<string | null>(null);
  private deleteId = '';
  protected cityId = '';
  protected date = '';

  // Saisie libre du cityId (avec suggestions) : permet de tester une ville inconnue ou Location en panne.
  protected readonly form = this.fb.group({
    cityId: null as number | null,
    date: '',
    summary: '',
    weatherDetail: this.fb.group({
      temperature: null as number | null, humidity: null as number | null,
      windSpeed: null as number | null, pressure: null as number | null,
    }),
  });

  constructor() {
    inject(LocationApiService).getAll().subscribe({ next: (c) => this.cities.set(c), error: () => this.cities.set([]) });
    this.load();
  }

  protected cityName(id: number): string { return this.names().get(id) ?? 'Ville inconnue'; }

  protected load(): void {
    this.api.getAll({ ...(this.cityId && { cityId: this.cityId }), ...(this.date && { date: this.date }) }).subscribe({
      next: (l) => { this.list.set(l); this.failed.set(false); },
      error: () => { this.list.set([]); this.failed.set(true); },
    });
  }

  protected open(modal: ModalComponent, id?: string): void {
    this.editId.set(id ?? null);
    this.form.reset();
    this.form.controls.cityId.enable();
    if (id === undefined) return modal.open();
    this.api.getById(id).subscribe({
      next: (f) => {
        this.form.patchValue(f);
        this.form.controls.cityId.disable(); // non modifiable côté backend
        modal.open();
      },
      error: () => this.load(),
    });
  }
  protected askDelete(modal: ModalComponent, id: string): void {
    this.deleteId = id;
    modal.open();
  }

  protected readonly save = () => {
    const id = this.editId(), body = this.form.getRawValue() as ForecastRequest;
    return id === null ? this.api.create(body) : this.api.update(id, body);
  };
  protected readonly confirmDelete = () => this.api.delete(this.deleteId);
}
