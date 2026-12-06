import { DatePipe, formatDate } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  LABELS_STATUT_RESSOURCE,
  LABELS_TYPE_RESSOURCE,
  TypeRessource,
} from '../../../core/models/enums';
import { CalendrierRessourceEntry, DisponibiliteRessource } from '../../../core/models/ressource.model';
import { RessourceService } from '../../../core/services/ressource.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

/** Fuseau métier (Africa/Tunis, UTC+1 toute l'année). */
const FUSEAU_METIER = '+0100';

type FiltreDisponibilite = 'toutes' | 'disponibles' | 'indisponibles';

/**
 * Ressources de la coopérative, affichées selon leur disponibilité à la date choisie
 * (aujourd'hui par défaut) : une ressource libre aujourd'hui peut être prise demain.
 */
@Component({
  imports: [ReactiveFormsModule, DatePipe],
  selector: 'app-liste-ressources',
  styleUrl: './liste-ressources.scss',
  templateUrl: './liste-ressources.html',
})
export class ListeRessources implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly ressourceService = inject(RessourceService);

  readonly labelsType = LABELS_TYPE_RESSOURCE;
  readonly labelsStatut = LABELS_STATUT_RESSOURCE;
  readonly types: TypeRessource[] = ['OUVRIER', 'TRACTEUR', 'BENNE', 'MATERIEL'];

  readonly aujourdhui = formatDate(new Date(), 'yyyy-MM-dd', 'fr-FR', FUSEAU_METIER);
  readonly date = signal(this.aujourdhui);
  readonly filtre = signal<FiltreDisponibilite>('toutes');
  readonly ressources = signal<DisponibiliteRessource[]>([]);
  readonly chargement = signal(false);
  readonly afficherFormulaire = signal(false);
  readonly erreur = signal<string | null>(null);

  readonly ressourcesFiltrees = computed(() => {
    const filtre = this.filtre();
    return this.ressources().filter(
      (r) => filtre === 'toutes' || (filtre === 'disponibles' ? r.disponible : !r.disponible),
    );
  });
  readonly nombreDisponibles = computed(() => this.ressources().filter((r) => r.disponible).length);

  readonly calendrierRessourceId = signal<string | null>(null);
  readonly calendrierEntrees = signal<CalendrierRessourceEntry[]>([]);

  readonly form = this.fb.group({
    type: ['OUVRIER' as TypeRessource, Validators.required],
    libelle: ['', Validators.required],
  });

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    if (!this.date()) {
      return;
    }
    this.chargement.set(true);
    this.ressourceService.disponibilite(this.date()).subscribe({
      next: (ressources) => {
        this.ressources.set(ressources);
        this.chargement.set(false);
      },
      error: (err) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de charger les ressources.'));
      },
    });
  }

  surChangementDate(event: Event): void {
    this.date.set((event.target as HTMLInputElement).value);
    this.charger();
  }

  surChangementFiltre(event: Event): void {
    this.filtre.set((event.target as HTMLSelectElement).value as FiltreDisponibilite);
  }

  ajouter(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set(this.form.controls.libelle.invalid ? 'Il manque le libellé de la ressource.' : 'Choisissez le type de la ressource.');
      return;
    }
    this.erreur.set(null);
    const valeurs = this.form.getRawValue();
    this.ressourceService.create({ type: valeurs.type!, libelle: valeurs.libelle! }).subscribe({
      next: () => {
        this.form.reset({ type: 'OUVRIER', libelle: '' });
        this.afficherFormulaire.set(false);
        this.charger();
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de créer la ressource.')),
    });
  }

  voirCalendrier(ressource: DisponibiliteRessource): void {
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
