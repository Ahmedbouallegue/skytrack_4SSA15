
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { ModalComponent } from '../../../../shared/components/modal';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { PreferenceApiService } from '../../data/preference-api.service';
import { UserPreference } from '../../models/preference.model';

@Component({
  selector: 'app-preferences-page',
  imports: [
    ReactiveFormsModule,
    EmptyStateComponent,
    ModalComponent,
    PageHeaderComponent
  ],
  template: `
    <st-page-header
      heading="Préférences"
      sub="Gestion des préférences utilisateurs (Analytics & Preferences Service).">

      <button class="btn btn-primary" type="button"
              (click)="openForm(modal)">
        <i class="bi bi-plus-lg" aria-hidden="true"></i>
        Nouvelles préférences
      </button>
    </st-page-header>

    <!-- Statistics -->
    <div class="row g-3 mb-4">
      <div class="col-md-4">
        <div class="card p-3 h-100">
          <span class="text-muted">Total utilisateurs</span>
          <h2 class="mt-2 mb-0">{{ preferences().length }}</h2>
        </div>
      </div>

      <div class="col-md-4">
        <div class="card p-3 h-100">
          <span class="text-muted">Alertes activées</span>
          <h2 class="text-success mt-2 mb-0">
            {{ enabledCount() }}
          </h2>
        </div>
      </div>

      <div class="col-md-4">
        <div class="card p-3 h-100">
          <span class="text-muted">Alertes désactivées</span>
          <h2 class="text-warning mt-2 mb-0">
            {{ disabledCount() }}
          </h2>
        </div>
      </div>
    </div>

    <!-- Error message -->
    @if (error()) {
      <div class="alert alert-danger" role="alert">
        {{ error() }}
      </div>
    }

    <!-- Preferences table -->
    <section class="card" aria-labelledby="p-title">
      <div class="card-header">
        <h2 class="section-title" id="p-title">
          Liste des préférences
        </h2>

        <div class="filter-bar">
          <label class="visually-hidden" for="p-user">
            Rechercher par userId
          </label>

          <input
            #q
            class="form-control"
            id="p-user"
            type="search"
            placeholder="Rechercher par userId..."
            (input)="query.set(q.value)">

          <button class="btn btn-light"
                  type="button"
                  (click)="loadPreferences()">
            <i class="bi bi-arrow-clockwise"></i>
            Actualiser
          </button>
        </div>
      </div>

      @if (loading()) {
        <div class="p-4 text-center">
          <div class="spinner-border spinner-border-sm"
               role="status"></div>
          Chargement des préférences...
        </div>
      } @else if (filteredPreferences().length > 0) {
        <div class="table-responsive">
          <table class="table table-hover align-middle mb-0">
            <thead>
            <tr>
              <th>Utilisateur</th>
              <th>Unité</th>
              <th>Langue</th>
              <th>Alertes</th>
              <th>Actions</th>
            </tr>
            </thead>

            <tbody>
              @for (p of filteredPreferences(); track p.id) {
                <tr>
                  <td>
                    <span class="id-chip">{{ p.userId }}</span>
                  </td>

                  <td>
                    {{ p.temperatureUnit === 'CELSIUS'
                    ? '°C' : '°F' }}
                  </td>

                  <td>{{ p.language.toUpperCase() }}</td>

                  <td>
                    <span class="badge"
                          [class.text-bg-success]="p.alertsEnabled"
                          [class.text-bg-secondary]="!p.alertsEnabled">
                      {{ p.alertsEnabled
                      ? 'Activées' : 'Désactivées' }}
                    </span>
                  </td>

                  <td>
                    <div class="d-flex gap-2">
                      <button
                        class="btn btn-light btn-sm"
                        type="button"
                        (click)="openForm(modal, p)">
                        <i class="bi bi-pencil"></i>
                        Modifier
                      </button>

                      <button
                        class="btn btn-outline-danger btn-sm"
                        type="button"
                        [disabled]="deleting()"
                        (click)="deletePreference(p)">
                        <i class="bi bi-trash"></i>
                        Supprimer
                      </button>
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>

        <div class="p-3 text-muted">
          {{ filteredPreferences().length }}
          préférence(s) affichée(s)
        </div>
      } @else {
        <st-empty-state label="Aucune préférence trouvée" />
      }
    </section>

    <!-- Existing create/update modal -->
    <st-modal
      #modal
      [formGroup]="form"
      [heading]="editId() === null
        ? 'Nouvelles préférences'
        : 'Modifier les préférences'"
      [action]="save"
      (done)="saved()">

      <div class="row g-3">

        <div class="col-sm-6">
          <label class="form-label" for="f-user">userId</label>
          <input class="form-control" id="f-user"
                 formControlName="userId" required>
          <div class="invalid-feedback">
            Le userId est obligatoire.
          </div>
        </div>

        <div class="col-sm-6">
          <label class="form-label" for="f-lang">Langue</label>
          <input class="form-control" id="f-lang"
                 formControlName="language" required>
          <div class="invalid-feedback">
            La langue est obligatoire.
          </div>
        </div>

        <div class="col-sm-6">
          <label class="form-label" for="f-unit">Unité</label>
          <select class="form-select" id="f-unit"
                  formControlName="temperatureUnit">
            <option value="CELSIUS">°C</option>
            <option value="FAHRENHEIT">°F</option>
          </select>
        </div>

        <div class="col-sm-6">
          <div class="form-check form-switch mt-4">
            <input class="form-check-input"
                   id="f-alerts"
                   type="checkbox"
                   role="switch"
                   formControlName="alertsEnabled">
            <label class="form-check-label" for="f-alerts">
              Alertes activées
            </label>
          </div>
        </div>

      </div>
    </st-modal>
  `,
})
export class PreferencesPage implements OnInit {
  private readonly api = inject(PreferenceApiService);

  protected readonly preferences = signal<UserPreference[]>([]);
  protected readonly query = signal('');
  protected readonly loading = signal(false);
  protected readonly deleting = signal(false);
  protected readonly error = signal('');
  protected readonly editId = signal<string | null>(null);

  protected readonly enabledCount = computed(() =>
    this.preferences().filter(p => p.alertsEnabled).length
  );

  protected readonly disabledCount = computed(() =>
    this.preferences().filter(p => !p.alertsEnabled).length
  );

  protected readonly filteredPreferences = computed(() => {
    const q = this.query().trim().toLowerCase();

    return this.preferences().filter(p =>
      p.userId.toLowerCase().includes(q)
    );
  });

  protected readonly form = inject(NonNullableFormBuilder).group({
    userId: '',
    temperatureUnit: 'CELSIUS' as UserPreference['temperatureUnit'],
    language: 'fr',
    alertsEnabled: true,
  });

  ngOnInit(): void {
    this.loadPreferences();
  }

  protected loadPreferences(): void {
    this.loading.set(true);
    this.error.set('');

    this.api.getAll().subscribe({
      next: (data) => {
        this.preferences.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de charger les préférences.');
        this.loading.set(false);
      }
    });
  }

  protected openForm(modal: ModalComponent, p?: UserPreference): void {
    this.editId.set(p?.userId ?? null);
    this.form.reset(p);

    if (p) {
      this.form.controls.userId.disable();
    } else {
      this.form.controls.userId.enable();
    }

    modal.open();
  }

  protected readonly save = () => {
    const id = this.editId();
    const body = this.form.getRawValue();

    return id === null
      ? this.api.create(body)
      : this.api.update(id, body);
  };

  protected saved(): void {
    this.query.set('');
    this.loadPreferences();
  }

  protected deletePreference(p: UserPreference): void {
    const confirmed = window.confirm(
      `Supprimer les préférences de l'utilisateur ${p.userId} ?`
    );

    if (!confirmed) return;

    this.deleting.set(true);
    this.error.set('');

    this.api.delete(p.userId).subscribe({
      next: () => {
        this.deleting.set(false);
        this.loadPreferences();
      },
      error: () => {
        this.deleting.set(false);
        this.error.set('Impossible de supprimer les préférences.');
      }
    });
  }
}
