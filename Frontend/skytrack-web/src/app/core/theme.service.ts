import { Injectable, computed, effect, signal } from '@angular/core';

export type Theme = 'system' | 'light' | 'dark';
const KEY = 'skytrack-color-scheme';

function readStored(): Theme {
  try {
    const v = localStorage.getItem(KEY);
    return v === 'light' || v === 'dark' ? v : 'system';
  } catch {
    return 'system';
  }
}

@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly media = matchMedia('(prefers-color-scheme: dark)');
  private readonly systemDark = signal(this.media.matches);
  readonly choice = signal<Theme>(readStored());
  readonly resolved = computed(() => {
    const c = this.choice();
    return c === 'system' ? (this.systemDark() ? 'dark' : 'light') : c;
  });

  constructor() {
    this.media.addEventListener('change', (e) => this.systemDark.set(e.matches));
    effect(() => {
      const c = this.choice();
      document.querySelector<HTMLMetaElement>('meta[name="color-scheme"]')!.content = c === 'system' ? 'light dark' : c;
      document.documentElement.setAttribute('data-bs-theme', this.resolved());
      try {
        if (c === 'system') localStorage.removeItem(KEY);
        else localStorage.setItem(KEY, c);
      } catch {
        // stockage bloqué : le thème s'applique quand même à cette page
      }
    });
  }
}
