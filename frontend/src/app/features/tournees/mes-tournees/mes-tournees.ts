import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { LABELS_STATUT_TOURNEE } from '../../../core/models/enums';
import { TourneeDetail } from '../../../core/models/tournee.model';
import { TourneeService } from '../../../core/services/tournee.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule, ReactiveFormsModule],
  selector: 'app-mes-tournees',
  styleUrl: './mes-tournees.scss',
  templateUrl: './mes-tournees.html',
})
export class MesTournees implements OnInit {
  private readonly fb = inject(FormBuilder);

  readonly tournees = signal<TourneeDetail[]>([]);
  readonly erreur = signal<string | null>(null);
  readonly labelsStatut = LABELS_STATUT_TOURNEE;

  readonly form = this.fb.group({
    avancement: [0, [Validators.min(0), Validators.max(1)]],
    quantiteTotaleRecoltee: [0, Validators.min(0)],
  });

  constructor(private readonly tourneeService: TourneeService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.tourneeService.mesTournees().subscribe((tournees) => this.tournees.set(tournees));
  }

  demarrer(tournee: TourneeDetail): void {
    this.erreur.set(null);
    this.tourneeService.demarrer(tournee.id).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de démarrer cette tournée.')),
    });
  }

  mettreAJour(tournee: TourneeDetail): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Avancement (0 à 1) et quantité récoltée (≥ 0) invalides.');
      return;
    }
    this.erreur.set(null);
    const valeurs = this.form.getRawValue();
    this.tourneeService
      .mettreAJourAvancement(tournee.id, {
        avancement: valeurs.avancement!,
        quantiteTotaleRecoltee: valeurs.quantiteTotaleRecoltee!,
      })
      .subscribe({
        next: () => this.charger(),
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de mettre à jour l’avancement.')),
      });
  }

  terminer(tournee: TourneeDetail): void {
    this.erreur.set(null);
    this.tourneeService.terminer(tournee.id).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de terminer cette tournée.')),
    });
  }
}
