import { Component, computed, input } from '@angular/core';

const SEVERITY: Record<string, { cls: string; icon: string; label: string }> = {
  CRITICAL: { cls: 'critical', icon: 'bi-exclamation-octagon-fill', label: 'Critique' },
  HIGH: { cls: 'serious', icon: 'bi-exclamation-triangle-fill', label: 'Sévère' },
  MEDIUM: { cls: 'warning', icon: 'bi-exclamation-circle-fill', label: 'Vigilance' },
  LOW: { cls: 'info', icon: 'bi-info-circle-fill', label: 'Faible' },
};

@Component({
  selector: 'st-status-chip',
  template: `<span class="status" [class]="'status-' + s().cls"><i class="bi" [class]="s().icon" aria-hidden="true"></i>{{ s().label }}</span>`,
})
export class StatusChipComponent {
  readonly severity = input.required<string>();
  protected readonly s = computed(
    () => SEVERITY[this.severity()] ?? { cls: 'neutral', icon: 'bi-question-circle', label: this.severity() },
  );
}
