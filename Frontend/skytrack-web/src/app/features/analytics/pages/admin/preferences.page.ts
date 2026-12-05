import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { PreferenceApiService } from '../../data/preference-api.service';
import { UserPreference } from '../../models/preference.model';

@Component({
  selector: 'app-preferences-page',
  imports: [ReactiveFormsModule, EmptyStateComponent, ModalComponent, PageHeaderComponent],
  template: `
    <st-page-header heading="Préférences" sub="Préférences par utilisateur (Analytics & Preferences Service).">
      <button class="btn btn-primary" type="button" (click)="openForm(modal)"><i class="bi bi-plus-lg" aria-hidden="true"></i>Nouvelles préférences</button>
    </st-page-header>
    <section class="card" aria-labelledby="p-title">
      <div class="card-header">
        <h2 class="section-title" id="p-title">Rechercher un utilisateur</h2>
        <form class="filter-bar" role="search" (submit)="search($event, q.value.trim())">
          <label class="visually-hidden" for="p-user">userId</label>
          <input #q class="form-control" id="p-user" type="search" placeholder="userId" required>
          <button class="btn btn-light" type="submit">Rechercher</button>
        </form>
      </div>
      @if (current(); as p) {
        <div class="list-flush">
          <div class="list-row"><span class="flex-grow-1">Utilisateur</span><span class="id-chip">{{ p.userId }}</span></div>
          <div class="list-row"><span class="flex-grow-1">Unité</span>{{ p.temperatureUnit }}</div>
          <div class="list-row"><span class="flex-grow-1">Langue</span>{{ p.language }}</div>
          <div class="list-row"><span class="flex-grow-1">Alertes</span>{{ p.alertsEnabled ? 'Activées' : 'Désactivées' }}</div>
          <div class="list-row"><button class="btn btn-light" type="button" (click)="openForm(modal, p)"><i class="bi bi-pencil" aria-hidden="true"></i>Modifier</button></div>
        </div>
      } @else { <st-empty-state label="Aucune préférence affichée" /> }
    </section>
    <st-modal #modal [formGroup]="form" [heading]="editId() === null ? 'Nouvelles préférences' : 'Modifier les préférences'" [action]="save" (done)="saved()">
      <div class="row g-3">
        <div class="col-sm-6"><label class="form-label" for="f-user">userId</label><input class="form-control" id="f-user" formControlName="userId" required><div class="invalid-feedback">Le userId est obligatoire.</div></div>
        <div class="col-sm-6"><label class="form-label" for="f-lang">Langue</label><input class="form-control" id="f-lang" formControlName="language" required><div class="invalid-feedback">La langue est obligatoire.</div></div>
        <div class="col-sm-6"><label class="form-label" for="f-unit">Unité</label><select class="form-select" id="f-unit" formControlName="temperatureUnit"><option value="CELSIUS">°C</option><option value="FAHRENHEIT">°F</option></select></div>
        <div class="col-sm-6"><div class="form-check form-switch mt-4"><input class="form-check-input" id="f-alerts" type="checkbox" role="switch" formControlName="alertsEnabled"><label class="form-check-label" for="f-alerts">Alertes activées</label></div></div>
      </div>
    </st-modal>`,
})
export class PreferencesPage {
  private readonly api = inject(PreferenceApiService);
  protected readonly current = signal<UserPreference | null>(null);
  protected readonly editId = signal<string | null>(null);
  protected readonly form = inject(NonNullableFormBuilder).group({
    userId: '', temperatureUnit: 'CELSIUS' as UserPreference['temperatureUnit'], language: 'fr', alertsEnabled: true,
  });

  protected search(e: Event, userId: string): void {
    e.preventDefault();
    if (userId) this.show(userId);
  }
  private show(userId: string): void {
    this.api.getById(userId).subscribe({ next: (p) => this.current.set(p), error: () => this.current.set(null) });
  }
  protected openForm(modal: ModalComponent, p?: UserPreference): void {
    this.editId.set(p?.userId ?? null);
    this.form.reset(p);
    if (p) this.form.controls.userId.disable();
    else this.form.controls.userId.enable();
    modal.open();
  }
  protected readonly save = () => {
    const id = this.editId(), body = this.form.getRawValue();
    return id === null ? this.api.create(body) : this.api.update(id, body);
  };
  protected saved(): void {
    this.show(this.form.getRawValue().userId.trim());
  }
}
