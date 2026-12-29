import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from './auth.service';

@Component({
  imports: [RouterLink],
  template: `
    <main class="container py-5">
      <h1>SkyTrack</h1>
      @if (auth.role()) {
        <a class="btn btn-primary" routerLink="/admin">Tableau de bord</a>
      } @else if (auth.authenticated()) {
        <p>Accès refusé. Ce compte ne possède aucun rôle SkyTrack.</p>
        <button class="btn btn-light" type="button" (click)="logout()">Se déconnecter</button>
      } @else if (auth.connectionFailed()) {
        <p>Connexion à Keycloak indisponible.</p>
        <a class="btn btn-light" href="/login">Réessayer</a>
      } @else {
        <button class="btn btn-primary" type="button" (click)="login()">Se connecter avec Keycloak</button>
      }
      @if (failed()) { <p role="alert">La connexion à Keycloak a échoué.</p> }
    </main>
  `,
})
export class LoginPage {
  protected readonly auth = inject(AuthService);
  protected readonly failed = signal(false);

  protected login(): void { void this.auth.login().catch(() => this.failed.set(true)); }
  protected logout(): void { void this.auth.logout().catch(() => this.failed.set(true)); }
}
