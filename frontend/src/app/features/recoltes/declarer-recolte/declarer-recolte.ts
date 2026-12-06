import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TypeRecolte } from '../../../core/models/enums';
import { Verger } from '../../../core/models/verger.model';
import { AuthService } from '../../../core/services/auth.service';
import { RecolteService } from '../../../core/services/recolte.service';
import { VergerService } from '../../../core/services/verger.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { ToastService } from '../../../core/services/toast.service';

@Component({
  imports: [ReactiveFormsModule],
  selector: 'app-declarer-recolte',
  styleUrl: './declarer-recolte.scss',
  templateUrl: './declarer-recolte.html',
})
export class DeclarerRecolte implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly toastService = inject(ToastService);

  readonly vergers = signal<Verger[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);

  readonly form = this.fb.group({
    vergerId: ['', Validators.required],
    type: ['PLANIFIEE' as TypeRecolte, Validators.required],
    dateSouhaitee: ['', Validators.required],
    quantiteEstimee: [100, [Validators.required, Validators.min(1)]],
    commentaire: [''],
  });

  constructor(
    private readonly vergerService: VergerService,
    private readonly recolteService: RecolteService,
    private readonly authService: AuthService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    const agriculteurId = this.authService.utilisateur()?.id;
    this.vergerService.findAll({ agriculteurId }).subscribe((vergers) => this.vergers.set(vergers));
  }

  soumettre(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez le verger, la date souhaitée et une quantité valide.');
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);
    const valeurs = this.form.getRawValue();
    this.recolteService
      .declarer({
        vergerId: valeurs.vergerId!,
        type: valeurs.type!,
        dateSouhaitee: new Date(valeurs.dateSouhaitee!).toISOString(),
        quantiteEstimee: valeurs.quantiteEstimee!,
        commentaire: valeurs.commentaire ?? undefined,
      })
      .subscribe({
        next: () => {
          this.enCours.set(false);
          // Message éphémère pour l'agriculteur ; la coopérative, elle, reçoit une
          // notification stockée (RecolteService.declarer côté backend).
          this.toastService.afficher('Votre demande de récolte a bien été envoyée à la coopérative.');
          this.router.navigate(['/recoltes/mes-recoltes']);
        },
        error: (err) => {
          this.enCours.set(false);
          this.erreur.set(messageErreurHttp(err, 'Impossible de déclarer cette récolte.'));
        },
      });
  }
}
