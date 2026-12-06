import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { LABELS_STATUT_RESSOURCE, LABELS_STATUT_TOURNEE, LABELS_TYPE_RESSOURCE, StatutTournee } from '../../../core/models/enums';
import { RessourceDetail, TourneeDetail } from '../../../core/models/tournee.model';
import { AuthService } from '../../../core/services/auth.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [DatePipe, DecimalPipe, RouterLink],
  selector: 'app-liste-tournees',
  styleUrl: './liste-tournees.scss',
  templateUrl: './liste-tournees.html',
})
export class ListeTournees implements OnInit {
  private readonly authService = inject(AuthService);

  readonly tournees = signal<TourneeDetail[]>([]);
  readonly erreur = signal<string | null>(null);
  readonly statutFiltre = signal<StatutTournee | ''>('');
  readonly duFiltre = signal<string>('');
  readonly auFiltre = signal<string>('');

  readonly labelsStatut = LABELS_STATUT_TOURNEE;
  readonly statuts: StatutTournee[] = ['PLANIFIEE', 'EN_COURS', 'TERMINEE', 'ANNULEE'];

  /** Mêmes rôles que PUT et PATCH /annuler côté backend (@PreAuthorize). */
  readonly peutAnnuler = computed(() => this.authService.hasAnyRole(['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR']));

  readonly labelsStatutRessource = LABELS_STATUT_RESSOURCE;
  readonly labelsTypeRessource = LABELS_TYPE_RESSOURCE;

  /**
   * Tournées planifiées qui comptent sur une ressource tombée en panne depuis : chargées
   * indépendamment des filtres, pour que l'alerte reste visible quoi qu'on affiche.
   */
  readonly aRemplacer = signal<TourneeDetail[]>([]);

  constructor(private readonly tourneeService: TourneeService) {}

  ngOnInit(): void {
    this.charger();
  }

  ressourcesEnPanne(tournee: TourneeDetail): RessourceDetail[] {
    return tournee.ressources.filter((r) => r.statut != null && r.statut !== 'DISPONIBLE');
  }

  /** Une panne ne concerne que les tournées encore à exécuter : l'historique reste tel qu'il a été réalisé. */
  estEnPanne(tournee: TourneeDetail, ressource: RessourceDetail): boolean {
    return (
      (tournee.statut === 'PLANIFIEE' || tournee.statut === 'EN_COURS') &&
      ressource.statut != null &&
      ressource.statut !== 'DISPONIBLE'
    );
  }

  aUneRessourceEnPanne(tournee: TourneeDetail): boolean {
    return tournee.statut === 'PLANIFIEE' && this.ressourcesEnPanne(tournee).length > 0;
  }

  private chargerTourneesARemplacer(): void {
    this.tourneeService.findAll({ statut: 'PLANIFIEE' }).subscribe({
      next: (tournees) => this.aRemplacer.set(tournees.filter((t) => this.aUneRessourceEnPanne(t))),
      error: () => this.aRemplacer.set([]),
    });
  }

  afficherARemplacer(): void {
    this.statutFiltre.set('PLANIFIEE');
    this.charger();
  }

  charger(): void {
    this.erreur.set(null);
    this.chargerTourneesARemplacer();
    this.tourneeService
      .findAll({
        statut: this.statutFiltre() || undefined,
        du: this.duFiltre() || undefined,
        au: this.auFiltre() || undefined,
      })
      .subscribe({
        next: (tournees) => this.tournees.set(tournees),
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger les tournées.')),
      });
  }

  surChangementStatut(event: Event): void {
    this.statutFiltre.set((event.target as HTMLSelectElement).value as StatutTournee | '');
    this.charger();
  }

  surChangementDu(event: Event): void {
    this.duFiltre.set((event.target as HTMLInputElement).value);
    this.charger();
  }

  surChangementAu(event: Event): void {
    this.auFiltre.set((event.target as HTMLInputElement).value);
    this.charger();
  }

  annuler(tournee: TourneeDetail): void {
    this.erreur.set(null);
    this.tourneeService.annuler(tournee.id).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible d’annuler cette tournée.')),
    });
  }
}
