import { Component, inject, signal } from '@angular/core';
import { EmptyStateComponent } from '../../../../shared/components/empty-state';
import { PageHeaderComponent } from '../../../../shared/components/page-header';
import { EventApiService } from '../../data/event-api.service';

@Component({
  selector: 'app-event-page',
  imports: [EmptyStateComponent, PageHeaderComponent],
  template: `
    <st-page-header heading="Événements" sub="Le service n’expose pour l’instant que GET /api/events/hello.">
      <button class="btn btn-light" type="button" (click)="load()"><i class="bi bi-arrow-clockwise" aria-hidden="true"></i>Actualiser</button>
    </st-page-header>
    <section class="card"><div class="card-body" aria-live="polite">
      @if (message(); as m) { <span class="font-mono">{{ m }}</span> }
      @else { <st-empty-state label="En attente de réponse" [failed]="failed()" /> }
    </div></section>`,
})
export class EventPage {
  private readonly api = inject(EventApiService);
  protected readonly message = signal('');
  protected readonly failed = signal(false);

  constructor() {
    this.load();
  }
  protected load(): void {
    this.api.hello().subscribe({
      next: (m) => { this.message.set(m); this.failed.set(false); },
      error: () => { this.message.set(''); this.failed.set(true); },
    });
  }
}
