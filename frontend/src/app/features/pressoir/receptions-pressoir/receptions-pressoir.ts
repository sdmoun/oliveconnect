import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { QualiteOlive } from '../../../core/models/enums';
import { Pressoir, ReceptionPressoir } from '../../../core/models/pressoir.model';
import { RessourceBenne } from '../../../core/models/ressource.model';
import { TourneeRecevable } from '../../../core/models/tournee.model';
import { AuthService } from '../../../core/services/auth.service';
import { PressoirService } from '../../../core/services/pressoir.service';
import { RessourceService } from '../../../core/services/ressource.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { UtilisateurService } from '../../../core/services/utilisateur.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule, ReactiveFormsModule],
  selector: 'app-receptions-pressoir',
  styleUrl: './receptions-pressoir.scss',
  templateUrl: './receptions-pressoir.html',
})
export class ReceptionsPressoir implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);

  readonly pressoirs = signal<Pressoir[]>([]);
  readonly bennes = signal<RessourceBenne[]>([]);
  readonly tournees = signal<TourneeRecevable[]>([]);
  readonly receptions = signal<ReceptionPressoir[]>([]);
  readonly pressoirSelectionne = signal<string | null>(null);
  readonly erreur = signal<string | null>(null);

  readonly estResponsablePressoir = computed(() => this.authService.role() === 'RESPONSABLE_PRESSOIR');

  readonly qualites: QualiteOlive[] = ['EXTRA', 'COURANTE', 'LAMPANTE'];

  readonly form = this.fb.group({
    tourneeId: ['', Validators.required],
    benneRessourceId: ['', Validators.required],
    poids: [0, [Validators.required, Validators.min(1)]],
    qualite: ['EXTRA' as QualiteOlive, Validators.required],
  });

  constructor(
    private readonly pressoirService: PressoirService,
    private readonly ressourceService: RessourceService,
    private readonly tourneeService: TourneeService,
    private readonly utilisateurService: UtilisateurService,
  ) {}

  ngOnInit(): void {
    this.ressourceService.bennesDisponibles().subscribe((bennes) => this.bennes.set(bennes));
    this.tourneeService.recevables().subscribe((tournees) => this.tournees.set(tournees));

    if (this.estResponsablePressoir()) {
      this.chargerMonProprePressoir();
    } else {
      this.pressoirService.findAll().subscribe((pressoirs) => this.pressoirs.set(pressoirs));
    }
  }

  /**
   * Un RESPONSABLE_PRESSOIR n'a qu'un seul pressoir (diagramme : ResponsablePressoir
   * "1" --> "1" Pressoir) : pas de sélection à faire, on affiche directement le sien
   * — cohérent avec le backend, qui ignore désormais l'id demandé dans l'URL pour ce rôle.
   */
  private chargerMonProprePressoir(): void {
    this.utilisateurService.moi().subscribe({
      next: (moi) => {
        const pressoirId = moi.profil?.pressoirId;
        if (!pressoirId) {
          this.erreur.set('Aucun pressoir ne vous est affecté.');
          return;
        }
        this.pressoirService.findById(pressoirId).subscribe((pressoir) => {
          this.pressoirs.set([pressoir]);
          this.selectionnerPressoir(pressoirId);
        });
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger votre pressoir.')),
    });
  }

  selectionnerPressoir(pressoirId: string): void {
    this.pressoirSelectionne.set(pressoirId);
    this.pressoirService.receptionsDuPressoir(pressoirId).subscribe((r) => this.receptions.set(r));
  }

  enregistrer(): void {
    const pressoirId = this.pressoirSelectionne();
    if (!pressoirId) {
      this.erreur.set('Sélectionnez un pressoir.');
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez la tournée, la benne, le poids et la qualité.');
      return;
    }
    this.erreur.set(null);
    const valeurs = this.form.getRawValue();
    this.pressoirService
      .enregistrerReception(pressoirId, {
        tourneeId: valeurs.tourneeId!,
        benneRessourceId: valeurs.benneRessourceId!,
        poids: valeurs.poids!,
        qualite: valeurs.qualite!,
      })
      .subscribe({
        next: () => {
          this.form.reset({ qualite: 'EXTRA', poids: 0 });
          this.selectionnerPressoir(pressoirId);
        },
        error: (err) => {
          this.erreur.set(messageErreurHttp(err, 'Impossible d’enregistrer la réception.'));
        },
      });
  }
}
