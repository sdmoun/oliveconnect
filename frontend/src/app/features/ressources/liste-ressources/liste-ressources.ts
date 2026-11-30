import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TypeRessource } from '../../../core/models/enums';
import { CalendrierRessourceEntry, Ressource } from '../../../core/models/ressource.model';
import { RessourceService } from '../../../core/services/ressource.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [ReactiveFormsModule, DatePipe],
  selector: 'app-liste-ressources',
  styleUrl: './liste-ressources.scss',
  templateUrl: './liste-ressources.html',
})
export class ListeRessources implements OnInit {
  private readonly fb = inject(FormBuilder);

  readonly ressources = signal<Ressource[]>([]);
  readonly afficherFormulaire = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly types: TypeRessource[] = ['OUVRIER', 'TRACTEUR', 'BENNE', 'MATERIEL'];

  readonly calendrierRessourceId = signal<string | null>(null);
  readonly calendrierEntrees = signal<CalendrierRessourceEntry[]>([]);

  readonly form = this.fb.group({
    type: ['OUVRIER' as TypeRessource, Validators.required],
    libelle: ['', Validators.required],
  });

  constructor(private readonly ressourceService: RessourceService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.ressourceService.findAll().subscribe((ressources) => this.ressources.set(ressources));
  }

  ajouter(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez le type et le libellé de la ressource.');
      return;
    }
    this.erreur.set(null);
    const valeurs = this.form.getRawValue();
    this.ressourceService
      .create({ type: valeurs.type!, libelle: valeurs.libelle! })
      .subscribe({
        next: () => {
          this.form.reset({ type: 'OUVRIER', libelle: '' });
          this.afficherFormulaire.set(false);
          this.charger();
        },
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de créer la ressource.')),
      });
  }

  voirCalendrier(ressource: Ressource): void {
    if (this.calendrierRessourceId() === ressource.id) {
      this.calendrierRessourceId.set(null);
      return;
    }
    this.ressourceService.calendrier(ressource.id).subscribe((entrees) => {
      this.calendrierEntrees.set(entrees);
      this.calendrierRessourceId.set(ressource.id);
    });
  }
}
