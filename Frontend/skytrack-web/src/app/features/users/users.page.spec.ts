import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MyProfilePage } from './my-profile.page';
import { UsersPage } from './users.page';

const profile = {
  id: 42, username: 'demo', email: 'demo@example.invalid', firstName: 'Demo', lastName: 'SkyTrack',
  active: true, linked: true, createdAt: '2026-12-29T12:00:00Z', updatedAt: '2026-12-29T12:00:00Z',
};

describe('SkyTrack user pages', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('filters records and opens the real detail URL', () => {
    const fixture = TestBed.createComponent(UsersPage);
    http.expectOne('/api/users').flush([profile]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('tbody').textContent).toContain('demo@example.invalid');
    fill(fixture, '#user-search', 'absent');
    expect(fixture.nativeElement.querySelector('tbody').textContent).toContain('Aucun profil trouvé');
    fill(fixture, '#user-search', 'demo');
    fixture.nativeElement.querySelector('tbody button').click();
    http.expectOne('/api/users/42').flush(profile);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#managed-email').readOnly).toBe(true);
  });

  it('deletes a user only after confirmation', () => {
    const fixture = TestBed.createComponent(UsersPage);
    http.expectOne('/api/users').flush([profile]);
    fixture.detectChanges();
    fixture.nativeElement.querySelector('[aria-label="Supprimer demo"]').click();
    fixture.detectChanges();
    http.expectNone('/api/users/42/permanent');
    fixture.nativeElement.querySelector('st-modal form').dispatchEvent(new Event('submit'));
    http.expectOne({ url: '/api/users/42/permanent', method: 'DELETE' }).flush(null);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('tbody').textContent).not.toContain('demo@example.invalid');
  });

  it('associates a missing personal profile using names only', () => {
    const fixture = TestBed.createComponent(MyProfilePage);
    http.expectOne('/api/users/me').flush(null, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    fill(fixture, '#my-first', 'Demo');
    fill(fixture, '#my-last', 'SkyTrack');
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    const request = http.expectOne({ url: '/api/users/me', method: 'PUT' });
    expect(request.request.body).toEqual({ firstName: 'Demo', lastName: 'SkyTrack' });
    request.flush(profile);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('demo@example.invalid');
  });
});

function fill(fixture: ComponentFixture<unknown>, selector: string, value: string): void {
  const input: HTMLInputElement = fixture.nativeElement.querySelector(selector);
  input.value = value;
  input.dispatchEvent(new Event('input'));
  fixture.detectChanges();
}
