import { Injectable, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter, map } from 'rxjs';
import { EtapeVisite, etapesVisite, ficheDeLaPage, publicDe } from '../aide/fiches-aide';
import { AuthService } from './auth.service';

/** « Plus tard » : ne plus reproposer la visite pendant cette session du navigateur. */
const CLE_PLUS_TARD = 'oliveconnect.visite.plusTard';

/**
 * État de l'aide en ligne, partagé par la barre du haut, le panneau d'aide et
 * la visite guidée : quel panneau est ouvert, à quelle étape en est la visite.
 */
@Injectable({ providedIn: 'root' })
export class AideService {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  private readonly url = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );

  // ---------------------------------------------------------------- Aide contextuelle
  readonly panneauOuvert = signal(false);
  /** Fiche de l'écran courant, pour le rôle courant. */
  readonly ficheCourante = computed(() => ficheDeLaPage(this.url(), publicDe(this.auth.role())));

  ouvrirPanneau(): void {
    this.panneauOuvert.set(true);
  }

  fermerPanneau(): void {
    this.panneauOuvert.set(false);
  }

  // ---------------------------------------------------------------- Visite guidée
  /** Identifiant de l'utilisateur qui a répondu « plus tard » dans cet onglet. */
  private readonly plusTardPour = signal(sessionStorage.getItem(CLE_PLUS_TARD));
  private readonly etapes = signal<EtapeVisite[]>([]);
  readonly indexEtape = signal<number | null>(null);

  /** Nouvel utilisateur (le serveur l'a dit à la connexion), qui n'a pas répondu « plus tard ». */
  readonly propositionVisible = computed(
    () =>
      this.auth.estConnecte() &&
      this.auth.utilisateur()?.visiteGuideeVue === false &&
      this.plusTardPour() !== this.auth.utilisateur()?.id &&
      this.indexEtape() === null,
  );

  readonly etapeCourante = computed(() => {
    const i = this.indexEtape();
    return i === null ? null : this.etapes()[i];
  });
  readonly nombreEtapes = computed(() => this.etapes().length);
  readonly estDerniere = computed(() => this.indexEtape() === this.etapes().length - 1);

  demarrerVisite(): void {
    const u = this.auth.utilisateur();
    if (!u) {
      return;
    }
    this.panneauOuvert.set(false);
    this.etapes.set(etapesVisite(u.role, u.prenom));
    this.indexEtape.set(0);
  }

  suivante(): void {
    const i = this.indexEtape();
    if (i === null) {
      return;
    }
    if (this.estDerniere()) {
      this.terminer();
    } else {
      this.indexEtape.set(i + 1);
    }
  }

  precedente(): void {
    const i = this.indexEtape();
    if (i !== null && i > 0) {
      this.indexEtape.set(i - 1);
    }
  }

  /** Fin de visite, ou « Passer » : dans les deux cas, ne plus la proposer à la connexion. */
  terminer(): void {
    this.indexEtape.set(null);
    this.marquerVue();
  }

  /** « Non merci » sur la proposition. */
  refuser(): void {
    this.marquerVue();
  }

  /** « Plus tard » : reproposée à la prochaine session, pas à chaque écran. */
  reporter(): void {
    const id = this.auth.utilisateur()?.id ?? null;
    if (id) {
      sessionStorage.setItem(CLE_PLUS_TARD, id);
    }
    this.plusTardPour.set(id);
  }

  private marquerVue(): void {
    // Masquée tout de suite dans cet onglet, sans attendre la réponse du serveur.
    this.reporter();
    if (this.auth.utilisateur()?.visiteGuideeVue === false) {
      // Échec réseau : sans conséquence, la visite sera simplement reproposée.
      this.auth.marquerVisiteGuideeVue().subscribe({ error: () => undefined });
    }
  }
}
