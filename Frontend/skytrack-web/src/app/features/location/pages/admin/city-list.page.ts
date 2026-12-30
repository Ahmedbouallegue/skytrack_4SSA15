import { AuthService } from '../../../../core/auth/auth.service';
import { DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { LocationApiService } from '../../data/location-api.service';
import { City, CityRequest, Region } from '../../models/location.model';

@Component({
  selector: 'app-city-list-page',
  imports: [DecimalPipe, ReactiveFormsModule, RouterLink, EmptyStateComponent, ModalComponent, PageHeaderComponent],
  templateUrl: './city-list.page.html',
})
export class CityListPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(LocationApiService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly regions = signal<Region[]>([]);
  protected readonly allRegions = signal<Region[]>([]);
  protected readonly cities = signal<City[]>([]);
  protected readonly selected = signal<Region | null>(null);
  protected readonly regionsFailed = signal(false);
  protected readonly citiesFailed = signal(false);
  protected readonly editId = signal<number | null>(null);
  protected readonly toDelete = signal({ kind: 'city' as 'city' | 'region', id: 0, name: '' });
  protected country = '';
  protected name = '';

  protected readonly regionForm = this.fb.group({ name: '', country: '' });
  protected readonly cityForm = this.fb.group({
    name: '', regionId: null as number | null, latitude: null as number | null, longitude: null as number | null,
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loadRegions();
    this.loadCities();
  }
  protected loadRegions(): void {
    this.api.getRegions().subscribe({ next: (r) => this.allRegions.set(r), error: () => this.allRegions.set([]) });
    this.api.getRegions(this.country).subscribe({
      next: (r) => { this.regions.set(r); this.regionsFailed.set(false); },
      error: () => { this.regions.set([]); this.regionsFailed.set(true); },
    });
  }
  protected loadCities(): void {
    const region = this.selected();
    const request: Observable<City[]> = region && !this.name
      ? this.api.getCitiesByRegion(region.id)
      : this.api.getAll({ ...(region && { regionId: region.id }), ...(this.name && { name: this.name }) });
    request.subscribe({
      next: (c) => { this.cities.set(c); this.citiesFailed.set(false); },
      error: () => { this.cities.set([]); this.citiesFailed.set(true); },
    });
  }

  protected select(id: number | null): void {
    if (id === null) {
      this.selected.set(null);
      this.loadCities();
    } else {
      this.api.getRegionById(id).subscribe({ next: (r) => { this.selected.set(r); this.loadCities(); }, error: () => this.loadRegions() });
    }
  }

  protected openRegion(modal: ModalComponent, id?: number): void {
    this.editId.set(id ?? null);
    this.regionForm.reset();
    if (id === undefined) return modal.open();
    this.api.getRegionById(id).subscribe({ next: (r) => { this.regionForm.patchValue(r); modal.open(); }, error: () => this.load() });
  }
  protected openCity(modal: ModalComponent, id?: number): void {
    this.editId.set(id ?? null);
    this.cityForm.reset({ regionId: this.selected()?.id ?? null });
    if (id === undefined) return modal.open();
    this.api.getById(id).subscribe({ next: (c) => { this.cityForm.patchValue(c); modal.open(); }, error: () => this.load() });
  }
  protected askDelete(modal: ModalComponent, kind: 'city' | 'region', item: City | Region): void {
    this.toDelete.set({ kind, id: item.id, name: item.name });
    modal.open();
  }

  protected readonly saveRegion = () => {
    const id = this.editId(), body = this.regionForm.getRawValue();
    return id === null ? this.api.createRegion(body) : this.api.updateRegion(id, body);
  };
  protected readonly saveCity = () => {
    const id = this.editId(), body = this.cityForm.getRawValue() as CityRequest;
    return id === null ? this.api.create(body) : this.api.update(id, body);
  };
  protected readonly confirmDelete = () => {
    const { kind, id } = this.toDelete();
    return kind === 'city' ? this.api.delete(id) : this.api.deleteRegion(id);
  };
  protected deleted(): void {
    const { kind, id } = this.toDelete();
    if (kind === 'region' && this.selected()?.id === id) this.selected.set(null);
    this.load();
  }
}
