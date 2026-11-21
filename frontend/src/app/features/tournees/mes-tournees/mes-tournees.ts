import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { LABELS_STATUT_TOURNEE } from '../../../core/models/enums';
import { Tournee } from '../../../core/models/tournee.model';
import { TourneeService } from '../../../core/services/tournee.service';

@Component({
  imports: [CommonModule, ReactiveFormsModule],
  selector: 'app-mes-tournees',
  styleUrl: './mes-tournees.scss',
  templateUrl: './mes-tournees.html',
})
export class MesTournees implements OnInit {
  private readonly fb = inject(FormBuilder);

  readonly tournees = signal<Tournee[]>([]);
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

  demarrer(tournee: Tournee): void {
    this.tourneeService.demarrer(tournee.id).subscribe(() => this.charger());
  }

  mettreAJour(tournee: Tournee): void {
    const valeurs = this.form.getRawValue();
    this.tourneeService
      .mettreAJourAvancement(tournee.id, {
        avancement: valeurs.avancement!,
        quantiteTotaleRecoltee: valeurs.quantiteTotaleRecoltee!,
      })
      .subscribe(() => this.charger());
  }

  terminer(tournee: Tournee): void {
    this.tourneeService.terminer(tournee.id).subscribe(() => this.charger());
  }
}
