import { Component, computed, input } from '@angular/core';

/**
 * Icônes de l'interface (trait 1,75 px, style « ligne ») dessinées en SVG inline :
 * nettes à toutes les tailles, colorées par currentColor, sans dépendance externe.
 */
const TRACES: Record<string, string> = {
  accueil: 'M3 10.5 12 3l9 7.5M5 9v11h5v-6h4v6h5V9',
  carte: 'M9 4 3 6v14l6-2 6 2 6-2V4l-6 2-6-2Zm0 0v14m6-12v14',
  verger: 'M12 21v-7m0 0c-4 0-7-2.7-7-6.5C5 4.5 8 3 12 3s7 1.5 7 4.5C19 11.3 16 14 12 14Zm-3 7h6',
  recolte: 'M4 9h16l-1.6 9.6a2 2 0 0 1-2 1.4H7.6a2 2 0 0 1-2-1.4L4 9Zm4 0 4-5 4 5',
  signaler: 'M12 3 2.5 19.5h19L12 3Zm0 6v5m0 3v.01',
  validation: 'M9 11.5 11.5 14 16 9.5M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Z',
  alerte: 'M6 16V11a6 6 0 1 1 12 0v5l1.5 2h-15L6 16Zm4 4h4',
  planifier: 'M4 6h16v14H4V6Zm0 4h16M8 3v5m8-5v5m-4 5v4m-2-2h4',
  tournee: 'M3 7h11v9H3V7Zm11 3h4l3 3v3h-7v-6Zm-9 9.5a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3Zm12 0a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3Z',
  ressource: 'M4 7.5 12 3l8 4.5v9L12 21l-8-4.5v-9Zm0 0 8 4.5m0 0 8-4.5M12 12v9',
  pressoir: 'M4 21V10l5 3V10l5 3V5h6v16H4Zm4-4h2m4 0h2',
  tableau: 'M4 20V10m6 10V4m6 16v-7m4 7H2',
  comptes: 'M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm-6 10a6 6 0 0 1 12 0m2-10a3 3 0 1 0 0-6m2 16a5 5 0 0 0-3-4.6',
  imports: 'M12 3v12m0 0-4-4m4 4 4-4M4 17v3h16v-3',
  profil: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm-7 9a7 7 0 0 1 14 0',
  deconnexion: 'M15 4h4v16h-4M10 8l-4 4 4 4m-4-4h11',
  menu: 'M4 6h16M4 12h16M4 18h16',
  aide: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Zm-2.6-11.6a2.6 2.6 0 1 1 3.6 2.4c-.6.3-1 .8-1 1.4v.8m0 3v.01',
  fermer: 'M6 6l12 12M18 6 6 18',
  cloche: 'M6 16V11a6 6 0 1 1 12 0v5l1.5 2h-15L6 16Zm4 4h4',
  calendrier: 'M4 6h16v14H4V6Zm0 4h16M8 3v5m8-5v5',
  liste: 'M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01',
  crayon: 'M4 20h4L19 9l-4-4L4 16v4Zm9-13 4 4',
  cadenas: 'M7 11V8a5 5 0 0 1 10 0v3M5 11h14v10H5V11Zm7 4v2',
  repere: 'M12 21s-6.5-5.6-6.5-11a6.5 6.5 0 0 1 13 0c0 5.4-6.5 11-6.5 11Zm0-8.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z',
};

@Component({
  selector: 'app-icone',
  template: `
    <svg
      [attr.width]="taille()"
      [attr.height]="taille()"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      stroke-width="1.75"
      stroke-linecap="round"
      stroke-linejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path [attr.d]="trace()" />
    </svg>
  `,
  styles: `
    :host {
      display: inline-flex;
      flex: none;
    }
  `,
})
export class Icone {
  readonly nom = input.required<string>();
  readonly taille = input(18);
  readonly trace = computed(() => TRACES[this.nom()] ?? '');
}
