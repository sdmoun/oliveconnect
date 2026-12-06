import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FICHES_AIDE, FicheAide, ficheVisible, publicDe } from '../../../core/aide/fiches-aide';
import { AideService } from '../../../core/services/aide.service';
import { AuthService } from '../../../core/services/auth.service';
import { Icone } from '../../../shared/icone/icone';

/** Texte sans accents ni majuscules, pour une recherche tolérante (« recolte » trouve « Récolte »). */
function normaliser(texte: string): string {
  return texte.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

function texteDe(fiche: FicheAide): string {
  return normaliser([fiche.titre, fiche.resume, ...fiche.sections.flatMap((s) => [s.titre, ...s.points])].join(' '));
}

/**
 * Page /aide (publique) : toutes les fiches d'aide utiles à l'utilisateur
 * courant — son rôle, ou les écrans publics pour un visiteur — avec une
 * recherche, et le lancement de la visite guidée.
 */
@Component({
  imports: [RouterLink, Icone],
  selector: 'app-centre-aide',
  styleUrl: './centre-aide.scss',
  templateUrl: './centre-aide.html',
})
export class CentreAide {
  private readonly auth = inject(AuthService);
  readonly aide = inject(AideService);
  readonly estConnecte = this.auth.estConnecte;

  readonly recherche = signal('');

  private readonly fichesDuPublic = computed(() => {
    const pub = publicDe(this.auth.role());
    return FICHES_AIDE.filter((fiche) => ficheVisible(fiche, pub));
  });

  readonly fiches = computed(() => {
    const mots = normaliser(this.recherche()).split(/\s+/).filter(Boolean);
    return this.fichesDuPublic().filter((fiche) => {
      const texte = texteDe(fiche);
      return mots.every((mot) => texte.includes(mot));
    });
  });

  /** Lien vers l'écran décrit, sauf s'il dépend d'un identifiant (/vergers/:id). */
  lienDe(fiche: FicheAide): string | null {
    return fiche.route.includes(':') ? null : fiche.route;
  }

  saisir(evenement: Event): void {
    this.recherche.set((evenement.target as HTMLInputElement).value);
  }
}
