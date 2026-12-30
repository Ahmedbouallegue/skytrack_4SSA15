import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { describe, expect, it } from 'vitest';
import { CityDetailPage } from './city-detail.page';

describe('CityDetailPage', () => {
  it('keeps the other blocks when one service is down', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '3' }) } } },
      ],
    });
    const fixture = TestBed.createComponent(CityDetailPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/cities/3').flush({ id: 3, name: 'Sousse', latitude: 35.8, longitude: 10.6, regionId: 1, regionName: 'Sahel', country: 'Tunisie' });
    const weatherDetail = { temperature: 21, humidity: 60, windSpeed: 12, pressure: 1015 };
    http.expectOne('/api/forecasts?cityId=3').flush([
      { id: 'old', cityId: 3, date: '2000-01-01', summary: 'Passée', weatherDetail },
      { id: 'new', cityId: 3, date: '2999-01-01', summary: 'Ensoleillé', weatherDetail },
    ]);
    http.expectOne('/api/alerts?cityId=3').flush(null, { status: 503, statusText: 'Service Unavailable' });
    http.expectOne('/api/events?cityId=3').flush([
      { id: 9, name: 'Marathon', description: null, cityId: 3, organizerId: 1, startDate: '2999-01-01T08:00:00', capacity: 10, registeredCount: 4, remainingPlaces: 6 },
    ]);
    await fixture.whenStable();
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    for (const expected of ['Sousse', 'Ensoleillé', 'Marathon', 'Données indisponibles']) expect(text).toContain(expected);
    expect(text).not.toContain('Passée');
    http.verify();
  });
});
