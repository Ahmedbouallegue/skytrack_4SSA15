import { Component, inject } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Dropdown, Offcanvas } from 'bootstrap';
import { filter } from 'rxjs';
import { Theme, ThemeService } from '../../core/theme.service';

@Component({
  selector: 'app-admin-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './admin-layout.html',
})
export class AdminLayout {
  protected readonly theme = inject(ThemeService);
  protected readonly nav = [
    { section: 'Vue d’ensemble', links: [{ path: '/admin', icon: 'bi-grid-1x2', label: 'Tableau de bord', port: 8080 }] },
    {
      section: 'Météo',
      links: [
        { path: '/admin/previsions', icon: 'bi-cloud-sun', label: 'Prévisions', port: 8082 },
        { path: '/admin/alertes', icon: 'bi-bell', label: 'Alertes', port: 8083 },
        { path: '/admin/stations', icon: 'bi-broadcast', label: 'Stations IoT', port: 8084 },
      ],
    },
    {
      section: 'Référentiel',
      links: [
        { path: '/admin/villes', icon: 'bi-geo-alt', label: 'Villes et régions', port: 8081 },
        { path: '/admin/evenements', icon: 'bi-calendar-event', label: 'Événements', port: 8088 },
      ],
    },
    { section: 'Compte', links: [{ path: '/admin/preferences', icon: 'bi-sliders', label: 'Préférences', port: 8085 }] },
  ];
  protected readonly themes: { value: Theme; icon: string; label: string }[] = [
    { value: 'system', icon: 'bi-circle-half', label: 'Système' },
    { value: 'light', icon: 'bi-sun', label: 'Clair' },
    { value: 'dark', icon: 'bi-moon-stars', label: 'Sombre' },
  ];

  constructor() {
    inject(Router)
      .events.pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe(() => Offcanvas.getInstance('#sidebar')?.hide());
  }

  protected openSidebar(el: HTMLElement): void {
    Offcanvas.getOrCreateInstance(el).show();
  }
  protected closeSidebar(el: HTMLElement): void {
    Offcanvas.getInstance(el)?.hide();
  }
  protected toggleMenu(el: HTMLElement): void {
    Dropdown.getOrCreateInstance(el, { autoClose: 'outside' }).toggle();
  }
  protected skip(e: Event, main: HTMLElement): void {
    e.preventDefault();
    main.focus();
  }
}
