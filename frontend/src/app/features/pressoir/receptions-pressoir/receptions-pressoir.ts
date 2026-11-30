import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { QualiteOlive } from '../../../core/models/enums';
import { Pressoir, ReceptionPressoir } from '../../../core/models/pressoir.model';
import { Ressource } from '../../../core/models/ressource.model';
import { PressoirService } from '../../../core/services/pressoir.service';
import { RessourceService } from '../../../core/services/ressource.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule, ReactiveFormsModule],
  selector: 'app-receptions-pressoir',
  styleUrl: './receptions-pressoir.scss',
  templateUrl: './receptions-pressoir.html',
})
export class ReceptionsPressoir implements OnInit {
  private readonly fb = inject(FormBuilder);

  readonly pressoirs = signal<Pressoir[]>([]);
  readonly bennes = signal<Ressource[]>([]);
  readonly receptions = signal<ReceptionPressoir[]>([]);
  readonly pressoirSelectionne = signal<string | null>(null);
  readonly erreur = signal<string | null>(null);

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
  ) {}

  ngOnInit(): void {
    this.pressoirService.findAll().subscribe((pressoirs) => this.pressoirs.set(pressoirs));
    this.ressourceService.findAll({ type: 'BENNE' }).subscribe((bennes) => this.bennes.set(bennes));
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
