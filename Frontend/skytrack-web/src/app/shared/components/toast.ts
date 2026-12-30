import { Component, Injectable, inject, signal } from '@angular/core';

interface Toast { id: number; message: string; error: boolean; }

@Injectable({ providedIn: 'root' })
export class ToastService {
  private nextId = 0;
  readonly toasts = signal<Toast[]>([]);

  show(message: string, error = false): void {
    const id = this.nextId++;
    this.toasts.update((l) => [...l, { id, message, error }]);
    setTimeout(() => this.close(id), error ? 8000 : 3500);
  }
  close(id: number): void {
    this.toasts.update((l) => l.filter((t) => t.id !== id));
  }
}

@Component({
  selector: 'st-toast',
  template: `
    <div class="toast-container position-fixed bottom-0 end-0 p-3" aria-live="polite">
      @for (t of svc.toasts(); track t.id) {
        <div class="toast show align-items-center" role="status">
          <div class="d-flex align-items-center gap-2 p-3">
            <i class="bi" [class]="t.error ? 'bi-exclamation-octagon-fill text-danger' : 'bi-check-circle-fill text-success'" aria-hidden="true"></i>
            <div class="flex-grow-1 small fw-medium text-break">{{ t.message }}</div>
            <button type="button" class="btn-close btn-sm" aria-label="Fermer" (click)="svc.close(t.id)"></button>
          </div>
        </div>
      }
    </div>`,
})
export class ToastComponent {
  protected readonly svc = inject(ToastService);
}
