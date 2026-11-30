import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { LABELS_STATUT_ALERTE, StatutAlerte } from '../../../core/models/enums';
import { AlerteVerger } from '../../../core/models/alerte.model';
import { AlerteService } from '../../../core/services/alerte.service';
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

  constructor(private readonly alerteService: AlerteService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.alerteService.findAll().subscribe((alertes) => this.alertes.set(alertes));
  }

  traiter(alerte: AlerteVerger, statut: StatutAlerte): void {
    this.erreur.set(null);
    this.alerteService.traiter(alerte.id, statut).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de traiter cette alerte.')),
    });
  }
}
