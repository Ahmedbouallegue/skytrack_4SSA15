import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { PageHeaderComponent } from '../../../shared/components/page-header';
import { PreferenceApiService } from '../data/preference-api.service';
import { PersonalPreferenceRequest, UserPreference } from '../models/preference.model';

const defaults: PersonalPreferenceRequest = { temperatureUnit: 'CELSIUS', language: 'fr', alertsEnabled: true };

@Component({
  imports: [ReactiveFormsModule, PageHeaderComponent],
  template: `
    <st-page-header heading="Mes préférences" sub="Réglages de votre compte" />
    <form [formGroup]="form" (ngSubmit)="save()" class="card p-4">
      @if (failed()) { <p role="alert">Impossible de charger vos préférences.</p> }
      <label for="unit">Unité de température</label>
      <select id="unit" class="form-select mb-3" formControlName="temperatureUnit">
        <option value="CELSIUS">Celsius</option><option value="FAHRENHEIT">Fahrenheit</option>
      </select>
      <label for="language">Langue</label>
      <input id="language" class="form-control mb-3" formControlName="language" required>
      <label class="mb-3"><input type="checkbox" formControlName="alertsEnabled"> Recevoir les alertes</label>
      <div class="d-flex gap-2">
        <button class="btn btn-primary" type="submit" [disabled]="busy() || failed() || form.invalid">Enregistrer</button>
        @if (exists()) {
          <button class="btn btn-light" type="button" [disabled]="busy()" (click)="remove()">Supprimer</button>
        }
        @if (failed()) {
          <button class="btn btn-light" type="button" [disabled]="busy()" (click)="load()">Réessayer</button>
        }
      </div>
    </form>
  `,
})
export class MyPreferencesPage {
  private readonly api = inject(PreferenceApiService);
  protected readonly form = inject(NonNullableFormBuilder).group({
    ...defaults, language: [defaults.language, Validators.required],
  });
  protected readonly busy = signal(false);
  protected readonly exists = signal(false);
  protected readonly failed = signal(false);

  constructor() { this.load(); }

  protected load(): void {
    this.busy.set(true);
    this.failed.set(false);
    this.api.getMine().pipe(finalize(() => this.busy.set(false))).subscribe({
      next: preference => this.setPreference(preference),
      error: (error: HttpErrorResponse) => {
        if (error.status === 404) this.setPreference();
        else this.failed.set(true);
      },
    });
  }

  protected save(): void {
    if (this.form.invalid || this.busy() || this.failed()) return;
    this.busy.set(true);
    const fields = this.form.getRawValue();
    const request = this.exists() ? this.api.updateMine(fields) : this.api.createMine(fields);
    request.pipe(finalize(() => this.busy.set(false))).subscribe({
      next: preference => this.setPreference(preference), error: () => {},
    });
  }

  protected remove(): void {
    if (this.busy() || !window.confirm('Supprimer vos préférences ?')) return;
    this.busy.set(true);
    this.api.deleteMine().pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => this.setPreference(), error: () => {},
    });
  }

  private setPreference(preference?: UserPreference): void {
    this.exists.set(Boolean(preference));
    this.form.reset(preference ?? defaults);
  }
}
