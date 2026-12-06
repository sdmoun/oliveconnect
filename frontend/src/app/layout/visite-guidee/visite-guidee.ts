import { Component, ElementRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { AideService } from '../../core/services/aide.service';
import { AuthService } from '../../core/services/auth.service';

interface Cadre {
  top: number;
  left: number;
  width: number;
  height: number;
}

const MARGE = 12;
const LARGEUR_BULLE = 320;

/**
 * Visite guidée (sujet §III.1) : proposée à un nouvel utilisateur, elle met en
 * surbrillance, étape par étape, les éléments de l'interface marqués
 * data-visite="…" (liens du menu, cloche, bouton d'aide) avec une bulle
 * d'explication. Écrite sans bibliothèque : un cadre en position fixe posé sur
 * la cible, dont l'ombre géante assombrit tout le reste de l'écran.
 */
@Component({
  selector: 'app-visite-guidee',
  styleUrl: './visite-guidee.scss',
  templateUrl: './visite-guidee.html',
  host: {
    '(window:resize)': 'mesurer()',
    '(document:keydown)': 'clavier($event)',
  },
})
export class VisiteGuidee {
  readonly aide = inject(AideService);
  private readonly auth = inject(AuthService);
  readonly prenom = computed(() => this.auth.utilisateur()?.prenom ?? '');

  /** Position de l'élément mis en valeur ; null : bulle centrée (pas de cible). */
  readonly cadre = signal<Cadre | null>(null);
  private readonly titreEtape = viewChild<ElementRef<HTMLElement>>('titreEtape');
  private readonly titreProposition = viewChild<ElementRef<HTMLElement>>('titreProposition');

  /** Bulle à droite de la cible s'il y a la place (menu sur ordinateur), sinon dessous ou dessus. */
  readonly styleBulle = computed(() => {
    const c = this.cadre();
    const vw = window.innerWidth;
    const vh = window.innerHeight;
    const largeur = Math.min(LARGEUR_BULLE, vw - 2 * MARGE);
    if (!c) {
      return { width: `${largeur}px`, left: `${(vw - largeur) / 2}px`, top: '30vh' };
    }
    const gauche = Math.min(Math.max(c.left, MARGE), vw - largeur - MARGE);
    if (vw - (c.left + c.width) >= largeur + 2 * MARGE) {
      return {
        width: `${largeur}px`,
        left: `${c.left + c.width + MARGE}px`,
        top: `${Math.min(Math.max(c.top - 8, MARGE), vh - 260)}px`,
      };
    }
    if (vh - (c.top + c.height) >= 240) {
      return { width: `${largeur}px`, left: `${gauche}px`, top: `${c.top + c.height + MARGE}px` };
    }
    return { width: `${largeur}px`, left: `${gauche}px`, bottom: `${vh - c.top + MARGE}px` };
  });

  constructor() {
    // Nouvelle étape : attendre que le menu ait fini de glisser (téléphone), puis mesurer la cible.
    effect((nettoyer) => {
      const etape = this.aide.etapeCourante();
      this.cadre.set(null);
      if (!etape) {
        return;
      }
      const minuteur = setTimeout(() => {
        this.mesurer();
        this.titreEtape()?.nativeElement.focus();
      }, etape.dansMenu ? 260 : 30);
      nettoyer(() => clearTimeout(minuteur));
    });

    effect(() => {
      if (this.aide.propositionVisible()) {
        queueMicrotask(() => this.titreProposition()?.nativeElement.focus());
      }
    });
  }

  mesurer(): void {
    const cible = this.aide.etapeCourante()?.cible;
    const element = cible ? document.querySelector<HTMLElement>(`[data-visite="${cible}"]`) : null;
    const r = element?.getBoundingClientRect();
    if (!element || !r || r.width === 0) {
      this.cadre.set(null);
      return;
    }
    element.scrollIntoView({ block: 'nearest' });
    const apres = element.getBoundingClientRect();
    this.cadre.set({ top: apres.top - 4, left: apres.left - 4, width: apres.width + 8, height: apres.height + 8 });
  }

  clavier(evenement: KeyboardEvent): void {
    if (this.aide.indexEtape() === null) {
      return;
    }
    if (evenement.key === 'Escape') {
      this.aide.terminer();
    } else if (evenement.key === 'ArrowRight') {
      this.aide.suivante();
    } else if (evenement.key === 'ArrowLeft') {
      this.aide.precedente();
    }
  }
}
