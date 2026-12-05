import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { LABELS_STATUT_TOURNEE } from '../../../core/models/enums';
import { GeoPoint } from '../../../core/models/geo.model';
import { QuantiteRecolteeRequest, TourneeDetail } from '../../../core/models/tournee.model';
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
    avancement: [0, [Validators.required, Validators.min(0), Validators.max(100)]],
  });

  /** Un FormGroup par tournée EN_COURS, un contrôle par récolte — réutilisé pour la saisie
   *  progressive (mettreAJour, facultative) et pour la validation stricte au moment de terminer. */
  private readonly quantitesParTournee = new Map<string, FormGroup>();

  constructor(private readonly tourneeService: TourneeService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.tourneeService.mesTournees().subscribe((tournees) => {
      this.tournees.set(tournees);
      this.quantitesParTournee.clear();
      for (const tournee of tournees) {
        const controles: Record<string, unknown> = {};
        for (const recolte of tournee.recoltes) {
          controles[recolte.id] = this.fb.control<number | null>(null);
        }
        this.quantitesParTournee.set(tournee.id, this.fb.group(controles));
      }
    });
  }

  quantitesForm(tourneeId: string): FormGroup {
    return this.quantitesParTournee.get(tourneeId)!;
  }

  lienCarte(point: GeoPoint): string {
    return `https://www.google.com/maps?q=${point.latitude},${point.longitude}`;
  }

  /**
   * Même règle que TourneeService.verifierDateAtteinte côté backend (qui reste la seule
   * protection réelle, celle-ci n'est qu'un confort d'affichage) : comparaison par jour
   * calendaire dans le fuseau Africa/Tunis, pas l'heure locale du navigateur — un chef
   * d'équipe connecté depuis un autre fuseau ne doit pas voir une date différente de celle
   * qu'utilise le backend pour accepter ou refuser le démarrage.
   */
  private jourTunis(date: Date): string {
    return new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Tunis' }).format(date);
  }

  estPrevuDansLeFutur(tournee: TourneeDetail): boolean {
    return this.jourTunis(new Date(tournee.dateTournee)) > this.jourTunis(new Date());
  }

  datePrevue(tournee: TourneeDetail): string {
    const [annee, mois, jour] = this.jourTunis(new Date(tournee.dateTournee)).split('-');
    return `${jour}/${mois}/${annee}`;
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
      this.erreur.set('Avancement invalide (0 à 100 %).');
      return;
    }
    this.erreur.set(null);
    const valeurs = this.form.getRawValue();
    const quantites = this.quantitesSaisies(tournee.id);
    this.tourneeService
      .mettreAJourAvancement(tournee.id, {
        avancement: valeurs.avancement! / 100,
        quantites: quantites.length > 0 ? quantites : undefined,
      })
      .subscribe({
        next: () => this.charger(),
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de mettre à jour l’avancement.')),
      });
  }

  terminer(tournee: TourneeDetail): void {
    const groupe = this.quantitesForm(tournee.id);
    Object.values(groupe.controls).forEach((controle) => {
      controle.setValidators([Validators.required, Validators.min(0.01)]);
      controle.updateValueAndValidity();
    });
    if (groupe.invalid) {
      groupe.markAllAsTouched();
      this.erreur.set('Indiquez une quantité récoltée (> 0) pour chaque récolte avant de terminer.');
      return;
    }
    this.erreur.set(null);
    this.tourneeService.terminer(tournee.id, { quantites: this.quantitesSaisies(tournee.id) }).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de terminer cette tournée.')),
    });
  }

  private quantitesSaisies(tourneeId: string): QuantiteRecolteeRequest[] {
    const groupe = this.quantitesParTournee.get(tourneeId);
    if (!groupe) {
      return [];
    }
    return Object.entries(groupe.getRawValue())
      .filter(([, valeur]) => valeur !== null && (valeur as number) > 0)
      .map(([recolteId, valeur]) => ({ recolteId, quantiteRecoltee: valeur as number }));
  }
}
