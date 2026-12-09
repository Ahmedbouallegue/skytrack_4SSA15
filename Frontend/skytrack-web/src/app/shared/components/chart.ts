import { Component, ElementRef, OnDestroy, effect, inject, input, viewChild } from '@angular/core';
import { CategoryScale, Chart, LineController, LineElement, LinearScale, PointElement, Tooltip } from 'chart.js';
import { ThemeService } from '../../core/theme.service';

Chart.register(LineController, LineElement, PointElement, LinearScale, CategoryScale, Tooltip);

/** Courbe à une seule série ; la vue tableau est fournie par la page. */
@Component({
  selector: 'st-chart',
  template: `
    <div class="d-flex align-items-baseline justify-content-between mb-2">
      <h3 class="h6 mb-0">{{ label() }}</h3><span class="small text-3">{{ unit() }}</span>
    </div>
    <div class="chart-box sm"><canvas #c role="img" [attr.aria-label]="label() + ' sur la période'"></canvas></div>`,
})
export class ChartComponent implements OnDestroy {
  readonly label = input.required<string>();
  readonly unit = input.required<string>();
  readonly labels = input.required<string[]>();
  readonly data = input.required<number[]>();
  readonly slot = input(1);
  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('c');
  private readonly theme = inject(ThemeService);
  private chart?: Chart;

  constructor() {
    effect(() => {
      document.documentElement.setAttribute('data-bs-theme', this.theme.resolved());
      const style = getComputedStyle(document.documentElement);
      const css = (n: string) => style.getPropertyValue(n).trim();
      const color = css(`--st-series-${this.slot()}`);
      const unit = this.unit();
      const ticks = { color: css('--st-chart-axis') };
      this.chart?.destroy();
      this.chart = new Chart(this.canvas().nativeElement, {
        type: 'line',
        data: {
          labels: this.labels(),
          datasets: [{ label: this.label(), data: this.data(), borderColor: color, backgroundColor: color, borderWidth: 2, tension: 0.35, pointRadius: 2 }],
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          animation: false,
          interaction: { mode: 'index', intersect: false },
          plugins: { tooltip: { callbacks: { label: (c) => ` ${c.dataset.label} : ${c.parsed.y} ${unit}` } } },
          scales: {
            x: { grid: { display: false }, ticks: { ...ticks, maxRotation: 0, autoSkipPadding: 16 } },
            y: { grid: { color: css('--st-chart-grid') }, ticks: { ...ticks, maxTicksLimit: 6 } },
          },
        },
      });
    });
  }

  ngOnDestroy(): void {
    this.chart?.destroy();
  }
}
