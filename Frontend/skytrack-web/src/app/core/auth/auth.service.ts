import { Injectable, computed, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { environment } from '../../../environments/environment';

export type AppRole = 'admin' | 'user';
const returnPathKey = 'skytrack.return-path';
const isAppPath = (path: string | null): path is string => !!path && /^\/admin(?:\/|$)/.test(path);

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly callback = `${window.location.origin}/`;
  private readonly keycloak = new Keycloak(environment.keycloak);
  private readonly session = signal<{ username: string; roles: readonly string[] } | null>(null);
  private readonly unavailable = signal(false);

  readonly authenticated = computed(() => this.session() !== null);
  readonly username = computed(() => this.session()?.username);
  readonly role = computed(() => this.hasRole('admin') ? 'admin' : this.hasRole('user') ? 'user' : null);
  readonly isAdmin = computed(() => this.hasRole('admin'));
  readonly connectionFailed = this.unavailable.asReadonly();

  async initialize(): Promise<void> {
    const originalPath = window.location.pathname;
    if (isAppPath(originalPath)) this.rememberPath(originalPath);
    this.keycloak.onAuthSuccess = () => this.updateSession();
    this.keycloak.onAuthRefreshSuccess = () => this.updateSession();
    this.keycloak.onAuthLogout = () => this.session.set(null);
    this.keycloak.onTokenExpired = () => { void this.accessToken(); };
    try {
      await this.keycloak.init({
        onLoad: 'check-sso', flow: 'standard', pkceMethod: 'S256',
        redirectUri: this.callback, checkLoginIframe: false,
      });
      this.updateSession();
      if (this.keycloak.authenticated) this.restorePath();
    } catch {
      this.unavailable.set(true);
      this.session.set(null);
    }
  }

  hasRole(role: AppRole): boolean {
    return this.session()?.roles.includes(role) ?? false;
  }

  login(): Promise<void> {
    return this.keycloak.login({ redirectUri: this.callback });
  }

  logout(): Promise<void> {
    this.rememberPath(null);
    return this.keycloak.logout({ redirectUri: this.callback });
  }

  changePassword(): Promise<void> {
    this.rememberPath('/admin/mon-profil');
    return this.keycloak.login({ action: 'UPDATE_PASSWORD', prompt: 'login', redirectUri: this.callback });
  }

  async accessToken(): Promise<string | undefined> {
    if (!this.keycloak.authenticated) return undefined;
    try {
      await this.keycloak.updateToken(30);
      return this.keycloak.token;
    } catch {
      this.clearSession();
      return undefined;
    }
  }

  clearSession(): void {
    this.keycloak.clearToken();
    this.session.set(null);
  }

  private updateSession(): void {
    this.session.set(this.keycloak.authenticated ? {
      username: this.keycloak.tokenParsed?.['preferred_username'] ?? this.keycloak.subject ?? '',
      roles: this.keycloak.tokenParsed?.['email_verified'] === true
        ? this.keycloak.resourceAccess?.['analytics-preferences-service']?.roles ?? [] : [],
    } : null);
  }

  private rememberPath(path: string | null): void {
    try {
      if (path) window.sessionStorage.setItem(returnPathKey, path);
      else window.sessionStorage.removeItem(returnPathKey);
    } catch {
      // Sign-in still works when the browser blocks session storage.
    }
  }

  private restorePath(): void {
    try {
      const path = window.sessionStorage.getItem(returnPathKey);
      this.rememberPath(null);
      if (isAppPath(path) && window.location.pathname === '/') window.history.replaceState(null, '', path);
    } catch {
      // The Angular default route remains available.
    }
  }
}
