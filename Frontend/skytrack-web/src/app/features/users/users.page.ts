import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ModalComponent } from '../../shared/components/modal';
import { PageHeaderComponent } from '../../shared/components/page-header';
import { SaveUser, UserApiService, UserProfile, profileError } from './user-api.service';

const defaults: SaveUser = { username: '', email: '', firstName: '', lastName: '', active: true };

@Component({
  imports: [DatePipe, ReactiveFormsModule, ModalComponent, PageHeaderComponent],
  template: `
    <st-page-header heading="Utilisateurs" sub="Gestion des profils SkyTrack" />
    @if (error()) { <p class="alert alert-danger" role="alert">{{ error() }}</p> }
    @if (notice()) { <p class="alert alert-success" role="status">{{ notice() }}</p> }
    <section class="card p-4 mb-4" aria-label="Liste des utilisateurs">
      <div class="row g-3 align-items-end mb-3">
        <div class="col-md">
          <label for="user-search" class="form-label">Rechercher</label>
          <input id="user-search" type="search" class="form-control" (input)="query.set($any($event.target).value)">
        </div>
        <div class="col-md">
          <label for="user-filter" class="form-label">Statut</label>
          <select id="user-filter" class="form-select" (change)="filter.set($any($event.target).value)">
            <option value="all">Tous</option><option value="active">Actifs</option><option value="inactive">Désactivés</option>
          </select>
        </div>
        <div class="col-md-auto">
          <button type="button" class="btn btn-primary" [disabled]="busy()" (click)="create()">Nouveau profil</button>
        </div>
      </div>
      @if (busy()) { <p role="status">Chargement…</p> }
      <div class="table-responsive">
        <table class="table align-middle">
          <thead><tr><th scope="col">ID</th><th scope="col">Utilisateur</th><th scope="col">E-mail</th>
            <th scope="col">Statut</th><th scope="col">Action</th></tr></thead>
          <tbody>
            @for (user of visible(); track user.id) {
              <tr><td>{{ user.id }}</td><td>{{ user.username }}</td><td>{{ user.email }}</td>
                <td>{{ user.active ? 'Actif' : 'Désactivé' }}</td>
                <td><button type="button" class="btn btn-outline-primary btn-sm"
                    [disabled]="busy()" (click)="show(user.id)" [attr.aria-label]="'Détails de ' + user.username">Détails</button>
                  @if (!isMe(user)) {
                    <button type="button" class="btn btn-danger-soft btn-sm ms-2" [disabled]="busy()"
                      (click)="askDelete(deleteModal, user)" [attr.aria-label]="'Supprimer ' + user.username">Supprimer</button>
                  }</td></tr>
            } @empty {
              @if (!busy()) { <tr><td colspan="5">Aucun profil trouvé.</td></tr> }
            }
          </tbody>
        </table>
      </div>
      <button type="button" class="btn btn-light align-self-start" [disabled]="busy()" (click)="load()">Actualiser</button>
    </section>
    @if (editing()) {
      <form class="card p-4" [formGroup]="form" (ngSubmit)="save()">
        <h2 class="section-title">{{ selected() ? 'Modifier le profil' : 'Créer un profil' }}</h2>
        @if (selected(); as user) {
          <p>{{ user.linked ? 'Compte Keycloak associé' : 'En attente d’association Keycloak' }}</p>
          <p>Créé le {{ user.createdAt | date:'medium' }} · Modifié le {{ user.updatedAt | date:'medium' }}</p>
        } @else {
          <p>Le compte Keycloak pourra associer ce profil avec le même nom d’utilisateur et une adresse e-mail vérifiée.</p>
        }
        <div class="row g-3 mb-3">
          <div class="col-md-6"><label for="managed-username" class="form-label">Nom d’utilisateur</label>
            <input id="managed-username" class="form-control" formControlName="username" [readOnly]="selected()?.linked ?? false"></div>
          <div class="col-md-6"><label for="managed-email" class="form-label">E-mail</label>
            <input id="managed-email" type="email" class="form-control" formControlName="email" [readOnly]="selected()?.linked ?? false"></div>
          <div class="col-md-6"><label for="managed-first" class="form-label">Prénom</label>
            <input id="managed-first" class="form-control" formControlName="firstName"></div>
          <div class="col-md-6"><label for="managed-last" class="form-label">Nom</label>
            <input id="managed-last" class="form-control" formControlName="lastName"></div>
        </div>
        <label class="mb-3"><input type="checkbox" formControlName="active"> Profil actif</label>
        <div class="d-flex flex-wrap gap-2">
          <button type="submit" class="btn btn-primary" [disabled]="busy() || form.invalid">Enregistrer</button>
          @if (selected()?.active) {
            <button type="button" class="btn btn-outline-danger" [disabled]="busy()" (click)="deactivate()">Désactiver</button>
          }
          <button type="button" class="btn btn-light" [disabled]="busy()" (click)="editing.set(false)">Fermer</button>
        </div>
      </form>
    }
    <st-modal #deleteModal heading="Supprimer définitivement ?" submitLabel="Supprimer" [danger]="true" [action]="confirmDelete" (done)="deleted()">
      <p><strong>{{ toDelete()?.username }}</strong> ({{ toDelete()?.email }}) perdra son profil et ne pourra plus se connecter.</p>
      <p class="mb-0">Cette action est irréversible et réservée aux utilisateurs normaux : un administrateur ne peut pas être supprimé. Pour un blocage temporaire, utilisez « Désactiver » dans les détails.</p>
    </st-modal>
  `,
})
export class UsersPage {
  private readonly api = inject(UserApiService);
  private readonly auth = inject(AuthService);
  private readonly users = signal<UserProfile[]>([]);
  protected readonly query = signal('');
  protected readonly filter = signal('all');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected readonly editing = signal(false);
  protected readonly selected = signal<UserProfile | null>(null);
  protected readonly toDelete = signal<UserProfile | null>(null);
  protected readonly form = inject(NonNullableFormBuilder).group({
    username: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    active: true,
  });
  protected readonly visible = computed(() => {
    const query = this.query().trim().toLowerCase();
    const filter = this.filter();
    return this.users().filter(user =>
      (filter === 'all' || user.active === (filter === 'active')) &&
      [user.id, user.username, user.email, user.firstName, user.lastName]
        .some(field => String(field).toLowerCase().includes(query)));
  });

  constructor() { this.load(); }

  protected load(): void {
    this.begin();
    this.api.list().pipe(finalize(() => this.busy.set(false))).subscribe({
      next: users => this.users.set(users), error: this.handleError,
    });
  }

  protected create(): void {
    this.selected.set(null);
    this.form.reset(defaults);
    this.editing.set(true);
    this.error.set('');
    this.notice.set('');
  }

  protected show(id: number): void {
    this.begin();
    this.notice.set('');
    this.api.get(id).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: user => this.showProfile(user), error: this.handleError,
    });
  }

  protected save(): void {
    if (this.form.invalid || this.busy()) return;
    this.begin();
    this.notice.set('');
    const user = this.selected();
    const data = this.form.getRawValue();
    const request = user ? this.api.update(user.id, data) : this.api.create(data);
    request.pipe(finalize(() => this.busy.set(false))).subscribe({
      next: saved => this.recordChange(saved, 'Profil enregistré.'), error: this.handleError,
    });
  }

  protected deactivate(): void {
    const user = this.selected();
    if (!user?.active || this.busy()) return;
    this.begin();
    this.notice.set('');
    this.api.deactivate(user.id).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.users.update(users => users.map(profile => profile.id === user.id ? { ...profile, active: false } : profile));
        this.editing.set(false);
        this.notice.set('Profil désactivé.');
      },
      error: this.handleError,
    });
  }

  /** Le serveur refuse aussi la suppression de son propre compte. */
  protected isMe(user: UserProfile): boolean {
    return user.username.toLowerCase() === this.auth.username()?.toLowerCase();
  }

  protected askDelete(modal: ModalComponent, user: UserProfile): void {
    this.toDelete.set(user);
    this.error.set('');
    this.notice.set('');
    modal.open();
  }
  protected readonly confirmDelete = () => this.api.delete(this.toDelete()!.id);
  protected deleted(): void {
    const user = this.toDelete()!;
    this.users.update(users => users.filter(existing => existing.id !== user.id));
    if (this.selected()?.id === user.id) this.editing.set(false);
    this.notice.set(`${user.username} a été supprimé.`);
  }

  private begin(): void {
    this.busy.set(true);
    this.error.set('');
  }

  private showProfile(user: UserProfile): void {
    this.selected.set(user);
    this.form.reset(user);
    this.editing.set(true);
  }

  private recordChange(user: UserProfile, message: string): void {
    this.users.update(users => [...users.filter(existing => existing.id !== user.id), user].sort((a, b) => a.id - b.id));
    this.showProfile(user);
    this.notice.set(message);
  }

  private readonly handleError = (error: HttpErrorResponse): void => this.error.set(profileError(error));
}
