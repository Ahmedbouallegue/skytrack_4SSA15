import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'st-page-header',
  imports: [RouterLink],
  template: `
    <div class="page-header">
      <div>
        <nav aria-label="Fil d’Ariane"><ol class="breadcrumb">
          <li class="breadcrumb-item"><a routerLink="/admin">Accueil</a></li>
          <li class="breadcrumb-item active" aria-current="page">{{ heading() }}</li>
        </ol></nav>
        <h1 class="page-title">{{ heading() }}</h1>
        <p class="page-sub">{{ sub() }}</p>
      </div>
      <div class="page-actions d-flex flex-wrap gap-2"><ng-content /></div>
    </div>`,
})
export class PageHeaderComponent {
  readonly heading = input.required<string>();
  readonly sub = input.required<string>();
}
