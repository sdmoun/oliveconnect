import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { LABELS_STATUT_RECOLTE } from '../../../core/models/enums';
import { Recolte } from '../../../core/models/recolte.model';
import { RecolteService } from '../../../core/services/recolte.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

const ANNULABLES = new Set(['DEMANDEE', 'VALIDEE', 'PLANIFIEE']);

@Component({
  imports: [CommonModule, RouterLink],
  selector: 'app-mes-recoltes',
  styleUrl: './mes-recoltes.scss',
  templateUrl: './mes-recoltes.html',
})
export class MesRecoltes implements OnInit {
  readonly recoltes = signal<Recolte[]>([]);
  readonly labelsStatut = LABELS_STATUT_RECOLTE;
  readonly erreur = signal<string | null>(null);

  constructor(private readonly recolteService: RecolteService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.recolteService.mesRecoltes().subscribe((recoltes) => this.recoltes.set(recoltes));
  }

  estAnnulable(recolte: Recolte): boolean {
    return ANNULABLES.has(recolte.statut);
  }

  annuler(recolte: Recolte): void {
    this.erreur.set(null);
    this.recolteService.annuler(recolte.id).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible d’annuler cette récolte.')),
    });
  }
}
