import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import {
  LABELS_STATUT_ALERTE,
  LABELS_STATUT_RECOLTE,
  LABELS_TYPE_ALERTE,
  LABELS_TYPE_RECOLTE,
  StatutAlerte,
  TypeAlerte,
} from '../../../core/models/enums';
import { AlerteSolution, AlerteVerger } from '../../../core/models/alerte.model';
import { AlerteService } from '../../../core/services/alerte.service';
import { AuthService } from '../../../core/services/auth.service';
import { RecolteService } from '../../../core/services/recolte.service';
import { ToastService } from '../../../core/services/toast.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

const ICONES_TYPE: Record<TypeAlerte, string> = {
  MATURITE_OPTIMALE: '🫒',
  RAVAGEUR: '🐛',
  PLUIE: '🌧',
  AUTRE: '❓',
};

/**
 * File des alertes terrain. Pour chaque alerte ouverte, le responsable de collecte voit
 * la solution proposée selon le type (calculée côté serveur, AlerteSolutionService) et
 * les actions directes : valider une demande, planifier ou modifier une tournée, inviter
 * l'agriculteur à déclarer une récolte.
 */
@Component({
  imports: [DatePipe, RouterLink],
  selector: 'app-liste-alertes',
  styleUrl: './liste-alertes.scss',
  templateUrl: './liste-alertes.html',
})
export class ListeAlertes implements OnInit {
  private readonly alerteService = inject(AlerteService);
  private readonly recolteService = inject(RecolteService);
  private readonly authService = inject(AuthService);
  private readonly toastService = inject(ToastService);

  readonly labelsStatut = LABELS_STATUT_ALERTE;
  readonly labelsType = LABELS_TYPE_ALERTE;
  readonly labelsStatutRecolte = LABELS_STATUT_RECOLTE;
  readonly labelsTypeRecolte = LABELS_TYPE_RECOLTE;
  readonly icones = ICONES_TYPE;

  readonly alertes = signal<AlerteVerger[]>([]);
  readonly solutions = signal<Record<string, AlerteSolution>>({});
  readonly erreur = signal<string | null>(null);
  readonly actionEnCours = signal<string | null>(null);

  /** Solutions et actions : mêmes rôles que GET /api/alertes/solutions (@PreAuthorize). */
  readonly peutAgir = computed(() => this.authService.hasAnyRole(['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR']));

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.alerteService.findAll().subscribe({
      next: (alertes) => this.alertes.set(alertes),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger les alertes.')),
    });
    this.chargerSolutions();
  }

  private chargerSolutions(): void {
    if (!this.peutAgir()) {
      return;
    }
    this.alerteService.solutions().subscribe({
      next: (solutions) => this.solutions.set(Object.fromEntries(solutions.map((s) => [s.alerteId, s]))),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de calculer les solutions proposées.')),
    });
  }

  estOuverte(alerte: AlerteVerger): boolean {
    return alerte.statut === 'NOUVELLE' || alerte.statut === 'EN_COURS_TRAITEMENT';
  }

  traiter(alerte: AlerteVerger, statut: StatutAlerte): void {
    this.erreur.set(null);
    this.alerteService.traiter(alerte.id, statut).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de traiter cette alerte.')),
    });
  }

  validerRecolte(recolteId: string): void {
    this.erreur.set(null);
    this.actionEnCours.set(recolteId);
    this.recolteService.valider(recolteId).subscribe({
      next: () => {
        this.actionEnCours.set(null);
        this.toastService.afficher('Récolte validée : vous pouvez maintenant la planifier dans une tournée.');
        this.chargerSolutions();
      },
      error: (err) => {
        this.actionEnCours.set(null);
        this.erreur.set(messageErreurHttp(err, 'Impossible de valider cette récolte.'));
      },
    });
  }

  inviterDeclaration(alerte: AlerteVerger): void {
    this.erreur.set(null);
    this.actionEnCours.set(alerte.id);
    this.alerteService.inviterDeclaration(alerte.id).subscribe({
      next: () => {
        this.actionEnCours.set(null);
        this.toastService.afficher('L’agriculteur a été invité à déclarer une récolte.');
        this.charger();
      },
      error: (err) => {
        this.actionEnCours.set(null);
        this.erreur.set(messageErreurHttp(err, 'Impossible d’envoyer l’invitation.'));
      },
    });
  }
}
