import { Component, DestroyRef, ElementRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { CommonModule } from '@angular/common';
import { Icone } from '../../shared/icone/icone';
import { AppNotification } from '../../core/models/notification.model';
import { NotificationService } from '../../core/services/notification.service';
import { messageErreurHttp } from '../../core/utils/http-erreur';

/** Icône affichée devant chaque notification, selon l'événement qui l'a déclenchée. */
const ICONES_EVENEMENT: Record<string, string> = {
  // Reçues par l'agriculteur
  RECOLTE_VALIDEE: '👍',
  RECOLTE_PLANIFIEE: '📅',
  RECOLTE_RETIREE: '➖',
  RECOLTE_EN_COURS: '🚜',
  RECOLTE_TERMINEE: '🫒',
  TOURNEE_ANNULEE: '↩️',
  ALERTE_TRAITEE: '✅',
  INVITATION_RECOLTE: '📨',
  // Reçues par les responsables de collecte
  RECOLTE_DECLAREE: '🧺',
  RECOLTE_ANNULEE: '❌',
  ALERTE_SIGNALEE: '⚠️',
  PROBLEME_TERRAIN: '🚧',
  REPRISE_RECOLTE: '▶️',
  // Reçues par le chef d'équipe (TOURNEE_ANNULEE ci-dessus aussi)
  TOURNEE_ASSIGNEE: '🗓️',
  TOURNEE_MODIFIEE: '✏️',
  RESSOURCE_INDISPONIBLE: '🛠️',
  CAPACITE_PRESSOIR: '🏭',
  PRESSOIR_PRESQUE_PLEIN: '⚠️',
  // Reçues par les administrateurs
  DEMANDE_COMPTE: '🙋',
};

/** Fréquence de vérification du nombre de non lues (requête légère, servie par un index). */
const INTERVALLE_RAFRAICHISSEMENT_MS = 30_000;

@Component({
  imports: [CommonModule, Icone],
  selector: 'app-notifications-menu',
  styleUrl: './notifications-menu.scss',
  templateUrl: './notifications-menu.html',
  host: {
    '(document:click)': 'surClicDocument($event)',
    '(document:keydown.escape)': 'fermer()',
  },
})
export class NotificationsMenu implements OnInit {
  private readonly notificationService = inject(NotificationService);
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly destroyRef = inject(DestroyRef);

  readonly ouvert = signal(false);
  readonly notifications = signal<AppNotification[]>([]);
  readonly nonLues = signal(0);
  /** Nombre de notifications qui étaient nouvelles à l'ouverture (affiché dans l'en-tête du panneau). */
  readonly nouvellesALOuverture = signal(0);
  readonly chargement = signal(false);
  readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.rafraichirCompteur();
    // Sans cela, une notification reçue pendant la session (ex. nouvelle demande pour
    // un responsable) n'apparaîtrait qu'après un rechargement de la page. Arrêté
    // automatiquement à la destruction du menu (déconnexion).
    interval(INTERVALLE_RAFRAICHISSEMENT_MS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (!this.ouvert()) {
          this.rafraichirCompteur();
        }
      });
  }

  icone(notification: AppNotification): string {
    return ICONES_EVENEMENT[notification.typeEvenement] ?? '🔔';
  }

  basculer(): void {
    if (this.ouvert()) {
      this.fermer();
    } else {
      this.ouvrir();
    }
  }

  /**
   * Ouvrir le panneau = consulter ses notifications : le badge rouge disparaît tout de
   * suite et tout est marqué « lu » côté serveur en un seul appel. Les nouvelles restent
   * surlignées pendant cette consultation, pour que l'utilisateur voie lesquelles le sont.
   */
  private ouvrir(): void {
    this.ouvert.set(true);
    this.erreur.set(null);
    this.chargement.set(true);
    this.notificationService.mesNotifications().subscribe({
      next: (notifications) => {
        this.notifications.set(notifications);
        this.chargement.set(false);
        const nouvelles = notifications.filter((n) => !n.lue).length;
        this.nouvellesALOuverture.set(nouvelles);
        if (nouvelles > 0) {
          this.marquerToutesLues();
        }
      },
      error: (err) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de charger les notifications.'));
      },
    });
  }

  fermer(): void {
    if (!this.ouvert()) {
      return;
    }
    this.ouvert.set(false);
    // À la prochaine ouverture, plus rien n'est surligné : tout a été consulté.
    this.notifications.update((liste) => liste.map((n) => ({ ...n, lue: true })));
  }

  /** Clic en dehors du menu : on ferme le panneau. */
  surClicDocument(evenement: MouseEvent): void {
    if (this.ouvert() && !this.hote.nativeElement.contains(evenement.target as Node)) {
      this.fermer();
    }
  }

  private marquerToutesLues(): void {
    this.nonLues.set(0);
    this.notificationService.marquerToutesLues().subscribe({
      error: (err) => {
        this.erreur.set(messageErreurHttp(err, 'Impossible de marquer les notifications comme lues.'));
        this.rafraichirCompteur();
      },
    });
  }

  private rafraichirCompteur(): void {
    this.notificationService.compterNonLues().subscribe({
      next: (reponse) => this.nonLues.set(reponse.nonLues),
      // Compteur non critique : en cas d'échec, on n'affiche simplement pas de badge.
      error: () => this.nonLues.set(0),
    });
  }
}
