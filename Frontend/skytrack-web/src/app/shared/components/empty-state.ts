import { Component, input } from '@angular/core';

@Component({
  selector: 'st-empty-state',
  template: `
    <div class="empty">
      @if (failed()) {
        <span class="empty-icon"><i class="bi bi-cloud-slash" aria-hidden="true"></i></span>
        <div class="fw-semibold text-body">Données indisponibles</div>
        <div class="small">La requête a échoué. Vérifiez l’état du service dans le tableau de bord.</div>
      } @else {
        <span class="empty-icon"><i class="bi bi-inbox" aria-hidden="true"></i></span>
        <div class="fw-semibold text-body">{{ label() }}</div>
      }
    </div>`,
})
export class EmptyStateComponent {
  readonly label = input.required<string>();
  readonly failed = input(false);
}
