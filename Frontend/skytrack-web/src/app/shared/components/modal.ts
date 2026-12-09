import { Component, ElementRef, OnDestroy, inject, input, output, signal, viewChild } from '@angular/core';
import { FormGroupDirective } from '@angular/forms';
import { Modal } from 'bootstrap';
import { Observable } from 'rxjs';

let nextId = 0;

/** Modale de formulaire (avec [formGroup] sur l'hôte) ou de confirmation. Reste ouverte si l'action échoue. */
@Component({
  selector: 'st-modal',
  template: `
    <div #el class="modal" tabindex="-1" [attr.aria-labelledby]="id" aria-hidden="true">
      <div class="modal-dialog modal-dialog-centered">
        <form class="modal-content" novalidate [class.was-validated]="submitted()" (submit)="submit($event)">
          <div class="modal-header">
            <h2 class="modal-title h5" [id]="id">{{ heading() }}</h2>
            <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Fermer"></button>
          </div>
          <div class="modal-body"><ng-content /></div>
          <div class="modal-footer">
            <button type="button" class="btn btn-light" data-bs-dismiss="modal">Annuler</button>
            <button type="submit" class="btn" [class]="danger() ? 'btn-danger-soft' : 'btn-primary'" [disabled]="pending()">{{ submitLabel() }}</button>
          </div>
        </form>
      </div>
    </div>`,
})
export class ModalComponent implements OnDestroy {
  readonly heading = input.required<string>();
  readonly submitLabel = input('Enregistrer');
  readonly danger = input(false);
  readonly action = input.required<() => Observable<unknown>>();
  readonly done = output<void>();

  protected readonly id = `st-modal-${nextId++}`;
  protected readonly submitted = signal(false);
  protected readonly pending = signal(false);
  private readonly el = viewChild.required<ElementRef<HTMLElement>>('el');
  private readonly group = inject(FormGroupDirective, { self: true, optional: true });
  private modal?: Modal;

  open(): void {
    this.submitted.set(false);
    this.modal ??= new Modal(this.el().nativeElement);
    this.modal.show();
  }

  protected submit(e: Event): void {
    e.preventDefault();
    this.submitted.set(true);
    if (this.pending() || this.group?.invalid) return;
    this.pending.set(true);
    this.action()().subscribe({
      next: () => {
        this.modal?.hide();
        this.done.emit();
      },
      error: () => this.pending.set(false),
      complete: () => this.pending.set(false),
    });
  }

  ngOnDestroy(): void {
    if (!this.modal) return;
    this.modal.dispose();
    document.body.classList.remove('modal-open');
    document.body.style.overflow = document.body.style.paddingRight = '';
  }
}
