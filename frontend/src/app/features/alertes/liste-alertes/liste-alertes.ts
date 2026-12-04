import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { LABELS_STATUT_ALERTE, StatutAlerte } from '../../../core/models/enums';
import { AlerteVerger } from '../../../core/models/alerte.model';
import { Recolte } from '../../../core/models/recolte.model';
import { AlerteService } from '../../../core/services/alerte.service';
import { RecolteService } from '../../../core/services/recolte.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule],
  selector: 'app-liste-alertes',
  styleUrl: './liste-alertes.scss',
  templateUrl: './liste-alertes.html',
})
export class ListeAlertes implements OnInit {
  readonly alertes = signal<AlerteVerger[]>([]);
  readonly labelsStatut = LABELS_STATUT_ALERTE;
  readonly erreur = signal<string | null>(null);

  /** Récoltes en attente par alerte MATURITE_OPTIMALE (voir chargerRecoltesEnAttente). */
  readonly recoltesEnAttenteParAlerte = signal<Record<string, Recolte[]>>({});

  constructor(
    private readonly alerteService: AlerteService,
    private readonly recolteService: RecolteService,
  ) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.alerteService.findAll().subscribe((alertes) => {
      this.alertes.set(alertes);
      alertes
        .filter((a) => a.type === 'MATURITE_OPTIMALE' && (a.statut === 'NOUVELLE' || a.statut === 'EN_COURS_TRAITEMENT'))
        .forEach((a) => this.chargerRecoltesEnAttente(a.id));
    });
  }

  private chargerRecoltesEnAttente(alerteId: string): void {
    this.alerteService.recoltesEnAttente(alerteId).subscribe((recoltes) => {
      this.recoltesEnAttenteParAlerte.set({ ...this.recoltesEnAttenteParAlerte(), [alerteId]: recoltes });
    });
  }

  recoltesEnAttente(alerteId: string): Recolte[] {
    return this.recoltesEnAttenteParAlerte()[alerteId] ?? [];
  }

  traiter(alerte: AlerteVerger, statut: StatutAlerte): void {
    this.erreur.set(null);
    this.alerteService.traiter(alerte.id, statut).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de traiter cette alerte.')),
    });
  }

  validerRecolte(alerteId: string, recolteId: string): void {
    this.erreur.set(null);
    this.recolteService.valider(recolteId).subscribe({
      next: () => this.chargerRecoltesEnAttente(alerteId),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de valider cette récolte.')),
    });
  }
}
