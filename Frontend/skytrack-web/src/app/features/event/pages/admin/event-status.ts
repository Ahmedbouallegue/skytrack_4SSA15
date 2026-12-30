import { Component, computed, input } from '@angular/core';
import { EventStatus, SkyEvent, eventStatus } from '../../models/event.model';

const LABELS: Record<EventStatus, { cls: string; icon: string; label: string }> = {
  past: { cls: 'neutral', icon: 'bi-clock-history', label: 'Passé' },
  full: { cls: 'serious', icon: 'bi-door-closed-fill', label: 'Complet' },
  open: { cls: 'good', icon: 'bi-check-circle-fill', label: 'Ouvert' },
};

@Component({
  selector: 'app-event-status',
  template: `<span class="status" [class]="'status-' + s().cls"><i class="bi" [class]="s().icon" aria-hidden="true"></i>{{ s().label }}</span>`,
})
export class EventStatusComponent {
  readonly event = input.required<SkyEvent>();
  protected readonly s = computed(() => LABELS[eventStatus(this.event())]);
}
