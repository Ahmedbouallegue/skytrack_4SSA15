import { HttpClient, HttpContext, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { EXPECTED_NOT_FOUND } from '../../core/http-error.interceptor';

export interface ProfileNames {
  firstName: string;
  lastName: string;
}

export interface SaveUser extends ProfileNames {
  username: string;
  email: string;
  active: boolean;
}

export interface UserProfile extends SaveUser {
  id: number;
  linked: boolean;
  createdAt: string;
  updatedAt: string;
}

@Injectable({ providedIn: 'root' })
export class UserApiService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/users';

  list() { return this.http.get<UserProfile[]>(this.url); }
  get(id: number) { return this.http.get<UserProfile>(`${this.url}/${id}`); }
  create(profile: SaveUser) { return this.http.post<UserProfile>(this.url, profile); }
  update(id: number, profile: SaveUser) { return this.http.put<UserProfile>(`${this.url}/${id}`, profile); }
  deactivate(id: number) { return this.http.delete<void>(`${this.url}/${id}`); }
  /** Supprime le profil et le compte Keycloak. Irréversible. */
  delete(id: number) { return this.http.delete<void>(`${this.url}/${id}/permanent`); }
  getMine() {
    return this.http.get<UserProfile>(`${this.url}/me`, {
      context: new HttpContext().set(EXPECTED_NOT_FOUND, true),
    });
  }
  saveMine(names: ProfileNames) { return this.http.put<UserProfile>(`${this.url}/me`, names); }
}

export function profileError(error: HttpErrorResponse): string {
  switch (error.status) {
    case 400: return 'Vérifiez les champs du formulaire.';
    case 403: return 'Accès refusé. Vérifiez vos droits ou le statut de votre compte.';
    case 404: return 'Le profil est introuvable.';
    case 409: return 'Ce profil est en conflit avec les données enregistrées. Rechargez la page et vérifiez le nom d’utilisateur et l’adresse e-mail.';
    default: return 'Le service des utilisateurs est momentanément indisponible.';
  }
}
