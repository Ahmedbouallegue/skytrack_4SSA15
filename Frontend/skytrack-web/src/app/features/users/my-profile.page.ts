import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { PageHeaderComponent } from '../../shared/components/page-header';
import { UserApiService, UserProfile, profileError } from './user-api.service';

@Component({
  imports: [ReactiveFormsModule, PageHeaderComponent],
  template: `
    <st-page-header heading="Mon profil" sub="Votre profil SkyTrack associé à votre compte Keycloak" />
    @if (error()) { <p class="alert alert-danger" role="alert">{{ error() }}</p> }
    @if (saved()) { <p class="alert alert-success" role="status">Profil enregistré.</p> }
    @if (busy()) { <p role="status">Chargement…</p> }
    @if (ready()) {
      <form class="card p-4" [formGroup]="form" (ngSubmit)="save()">
        @if (profile(); as account) {
          <dl><dt>Nom d’utilisateur</dt><dd>{{ account.username }}</dd><dt>E-mail</dt><dd>{{ account.email }}</dd>
            <dt>Identifiant SkyTrack</dt><dd>{{ account.id }}</dd></dl>
        } @else {
          <p>Renseignez vos nom et prénom pour créer ou associer votre profil.</p>
        }
        <label for="my-first" class="form-label">Prénom</label>
        <input id="my-first" class="form-control mb-3" formControlName="firstName" autocomplete="given-name">
        <label for="my-last" class="form-label">Nom</label>
        <input id="my-last" class="form-control mb-3" formControlName="lastName" autocomplete="family-name">
        <button type="submit" class="btn btn-primary align-self-start" [disabled]="busy() || form.invalid">
          {{ profile() ? 'Enregistrer' : 'Associer mon profil' }}
        </button>
      </form>
    } @else if (!busy()) {
      <button type="button" class="btn btn-light" (click)="load()">Réessayer</button>
    }
    <div class="mt-3">
      <button type="button" class="btn btn-light" (click)="changePassword()" [disabled]="openingPasswordChange()">
        Changer le mot de passe
      </button>
      @if (passwordChangeFailed()) { <p role="alert">Impossible d’ouvrir la page de mot de passe Keycloak.</p> }
    </div>
  `,
})
export class MyProfilePage {
  private readonly api = inject(UserApiService);
  private readonly auth = inject(AuthService);
  protected readonly form = inject(NonNullableFormBuilder).group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
  });
  protected readonly profile = signal<UserProfile | null>(null);
  protected readonly ready = signal(false);
  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly error = signal('');
  protected readonly openingPasswordChange = signal(false);
  protected readonly passwordChangeFailed = signal(false);

  constructor() { this.load(); }

  protected changePassword(): void {
    this.openingPasswordChange.set(true);
    this.passwordChangeFailed.set(false);
    void this.auth.changePassword().catch(() => {
      this.openingPasswordChange.set(false);
      this.passwordChangeFailed.set(true);
    });
  }

  protected load(): void {
    this.busy.set(true);
    this.error.set('');
    this.api.getMine().pipe(finalize(() => this.busy.set(false))).subscribe({
      next: profile => this.showProfile(profile),
      error: (error: HttpErrorResponse) => {
        if (error.status === 404) this.ready.set(true);
        else if (error.status === 409)
          this.error.set('Votre compte correspond à un profil existant. Contactez un administrateur SkyTrack.');
        else this.error.set(profileError(error));
      },
    });
  }

  protected save(): void {
    if (this.form.invalid || this.busy()) return;
    this.busy.set(true);
    this.saved.set(false);
    this.error.set('');
    this.api.saveMine(this.form.getRawValue()).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: profile => { this.showProfile(profile); this.saved.set(true); },
      error: (error: HttpErrorResponse) => this.error.set(profileError(error)),
    });
  }

  private showProfile(profile: UserProfile): void {
    this.profile.set(profile);
    this.form.reset(profile);
    this.ready.set(true);
  }
}
