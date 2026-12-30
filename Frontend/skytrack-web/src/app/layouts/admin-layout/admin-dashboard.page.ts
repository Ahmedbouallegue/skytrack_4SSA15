import { KeyValuePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { PageHeaderComponent } from '../../shared/components/page-header';
import { Health, HealthService } from './health.service';

@Component({
  selector: 'app-admin-dashboard-page',
  imports: [PageHeaderComponent, KeyValuePipe],
  template: `
    <st-page-header heading="Tableau de bord" sub="État de chaque brique du backend.">
      <button class="btn btn-light" type="button" (click)="load()"><i class="bi bi-arrow-clockwise" aria-hidden="true"></i>Actualiser</button>
    </st-page-header>
    <section class="card" aria-labelledby="svc-title">
      <div class="card-header">
        <div><h2 class="section-title" id="svc-title">Santé des microservices</h2><p class="card-sub">Endpoint /actuator/health de chaque service</p></div>
        <span class="badge-soft primary" aria-live="polite">{{ up() }}/{{ services.length }} en ligne</span>
      </div>
      <div class="list-flush pb-2">
        @for (s of services; track s.id) {
          @let h = health()[s.id];
          <div class="list-row">
            <span class="stat-icon"><i class="bi" [class]="s.icon" aria-hidden="true"></i></span>
            <span class="flex-grow-1 min-w-0"><span class="cell-main d-block">{{ s.label }}</span><span class="cell-sub">
              :{{ s.port }}
              @for (c of h?.components | keyvalue; track c.key) { · {{ c.key }} {{ c.value.status }} }
            </span></span>
            @if (!h) {
              <span class="status status-neutral"><i class="bi bi-hourglass-split" aria-hidden="true"></i>Vérification…</span>
            } @else if (h.status === 'UP') {
              <span class="status status-good"><i class="bi bi-check-circle-fill" aria-hidden="true"></i>UP</span>
            } @else {
              <span class="status status-critical"><i class="bi bi-exclamation-octagon-fill" aria-hidden="true"></i>{{ h.status }}</span>
            }
          </div>
        }
      </div>
    </section>`,
})
export class AdminDashboardPage {
  private readonly api = inject(HealthService);
  protected readonly services = [
    { id: 'gateway', label: 'API Gateway', port: 8080, icon: 'bi-signpost-split' },
    { id: 'eureka', label: 'Eureka', port: 8761, icon: 'bi-diagram-3' },
    { id: 'location', label: 'Location Service', port: 8081, icon: 'bi-geo-alt' },
    { id: 'forecast', label: 'Forecast Service', port: 8082, icon: 'bi-cloud-sun' },
    { id: 'alert', label: 'Alert & Notification Service', port: 8083, icon: 'bi-bell' },
    { id: 'iot', label: 'IoT Sensor Service', port: 8084, icon: 'bi-broadcast' },
    { id: 'analytics', label: 'Analytics & Preferences Service', port: 8085, icon: 'bi-sliders' },
    { id: 'event', label: 'Event Service', port: 8088, icon: 'bi-calendar-event' },
    { id: 'users', label: 'User Service', port: 8080, icon: 'bi-people' },
  ];
  protected readonly health = signal<Record<string, Health | undefined>>({});
  protected readonly up = computed(() => Object.values(this.health()).filter((h) => h?.status === 'UP').length);

  constructor() {
    this.load();
  }

  protected load(): void {
    this.health.set({});
    for (const { id } of this.services) {
      this.api.get(id).subscribe((h) => this.health.update((all) => ({ ...all, [id]: h })));
    }
  }
}
