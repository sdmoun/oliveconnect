import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { RecolteDetaillee } from '../../../core/models/recolte.model';
import { Ressource } from '../../../core/models/ressource.model';
import { Utilisateur } from '../../../core/models/utilisateur.model';
import { RecolteService } from '../../../core/services/recolte.service';
import { RessourceService } from '../../../core/services/ressource.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { UtilisateurService } from '../../../core/services/utilisateur.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule, ReactiveFormsModule],
  selector: 'app-planifier-tournee',
  styleUrl: './planifier-tournee.scss',
  templateUrl: './planifier-tournee.html',
})
export class PlanifierTournee implements OnInit {
  private readonly fb = inject(FormBuilder);

  readonly recoltesValidees = signal<RecolteDetaillee[]>([]);
  readonly dateMinimum = new Date().toISOString().slice(0, 10);
  readonly chefsEquipe = signal<Utilisateur[]>([]);
  readonly ressourcesDisponibles = signal<Ressource[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly succes = signal(false);

  readonly recolteIdsChoisies = signal<Set<string>>(new Set());
  readonly ressourceIdsChoisies = signal<Set<string>>(new Set());

  readonly form = this.fb.group({
    dateTournee: ['', Validators.required],
    chefEquipeId: ['', Validators.required],
  });

  constructor(
    private readonly recolteService: RecolteService,
    private readonly ressourceService: RessourceService,
    private readonly utilisateurService: UtilisateurService,
    private readonly tourneeService: TourneeService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    this.recolteService.findAll('VALIDEE').subscribe((r) => this.recoltesValidees.set(r));
    this.utilisateurService.findByRole('CHEF_EQUIPE').subscribe((u) => this.chefsEquipe.set(u));
    this.form.get('dateTournee')!.valueChanges.subscribe((date) => this.rechargerRessourcesDisponibles(date));
  }

  private rechargerRessourcesDisponibles(date: string | null | undefined): void {
    this.ressourceIdsChoisies.set(new Set());
    if (!date) {
      this.ressourcesDisponibles.set([]);
      return;
    }
    this.ressourceService.disponibles({ date }).subscribe((r) => this.ressourcesDisponibles.set(r));
  }

  basculerRecolte(id: string): void {
    const ensemble = new Set(this.recolteIdsChoisies());
    ensemble.has(id) ? ensemble.delete(id) : ensemble.add(id);
    this.recolteIdsChoisies.set(ensemble);
  }

  basculerRessource(id: string): void {
    const ensemble = new Set(this.ressourceIdsChoisies());
    ensemble.has(id) ? ensemble.delete(id) : ensemble.add(id);
    this.ressourceIdsChoisies.set(ensemble);
  }

  soumettre(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez la date de la tournée et le chef d’équipe.');
      return;
    }
    if (this.recolteIdsChoisies().size === 0) {
      this.erreur.set('Sélectionnez au moins une récolte validée.');
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);

    const dateTournee = new Date(this.form.getRawValue().dateTournee!);
    const debut = new Date(dateTournee);
    debut.setHours(6, 0, 0, 0);
    const fin = new Date(dateTournee);
    fin.setHours(14, 0, 0, 0);

    this.tourneeService
      .planifier({
        dateTournee: dateTournee.toISOString(),
        chefEquipeId: this.form.getRawValue().chefEquipeId!,
        recolteIds: Array.from(this.recolteIdsChoisies()),
        ressources: Array.from(this.ressourceIdsChoisies()).map((ressourceId) => ({
          ressourceId,
          creneauDebut: debut.toISOString(),
          creneauFin: fin.toISOString(),
        })),
      })
      .subscribe({
        next: () => {
          this.enCours.set(false);
          this.succes.set(true);
          setTimeout(() => this.router.navigate(['/accueil']), 1000);
        },
        error: (err) => {
          this.enCours.set(false);
          this.erreur.set(messageErreurHttp(err, 'Impossible de planifier la tournée.'));
        },
      });
  }
}
