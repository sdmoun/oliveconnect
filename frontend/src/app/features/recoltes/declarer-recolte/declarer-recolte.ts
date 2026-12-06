import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { Icone } from '../../../shared/icone/icone';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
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
  imports: [Icone, ReactiveFormsModule],
  selector: 'app-declarer-recolte',
  styleUrl: './declarer-recolte.scss',
  templateUrl: './declarer-recolte.html',
})
export class DeclarerRecolte implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly toastService = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly vergers = signal<Verger[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  /** Vrai après un premier clic sur « Déclarer » : on montre alors les champs manquants. */
  readonly tentativeEnvoi = signal(false);
  /** Champs encore incomplets ou invalides, nommés en clair (mis à jour pendant la saisie). */
  readonly champsManquants = signal<string[]>([]);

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
    // Le résumé « Il manque : … » se met à jour à chaque saisie : un champ corrigé en disparaît.
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (this.tentativeEnvoi()) {
        this.champsManquants.set(this.listerChampsManquants());
      }
    });
    const agriculteurId = this.authService.utilisateur()?.id;
    this.vergerService.findAll({ agriculteurId }).subscribe((vergers) => this.vergers.set(vergers));
  }

  /** Message rouge sous un champ : seulement après une tentative d'envoi ou si le champ a été visité. */
  champEnErreur(nom: 'vergerId' | 'type' | 'dateSouhaitee' | 'quantiteEstimee'): boolean {
    const controle = this.form.controls[nom];
    return controle.invalid && (controle.touched || this.tentativeEnvoi());
  }

  /** Quantité vide (required) ou trop petite (min) : deux messages différents. */
  quantiteVide(): boolean {
    return this.form.controls.quantiteEstimee.hasError('required');
  }

  private listerChampsManquants(): string[] {
    const c = this.form.controls;
    const manquants: string[] = [];
    if (c.vergerId.invalid) {
      manquants.push('le verger');
    }
    if (c.type.invalid) {
      manquants.push('le type de récolte');
    }
    if (c.dateSouhaitee.invalid) {
      manquants.push('la date souhaitée');
    }
    if (c.quantiteEstimee.invalid) {
      manquants.push(this.quantiteVide() ? 'la quantité estimée' : 'une quantité estimée supérieure à 0 kg');
    }
    return manquants;
  }

  /** « a », « a et b », « a, b et c ». */
  formaterListe(elements: string[]): string {
    return elements.length <= 1
      ? (elements[0] ?? '')
      : elements.slice(0, -1).join(', ') + ' et ' + elements[elements.length - 1];
  }

  soumettre(): void {
    this.tentativeEnvoi.set(true);
    this.champsManquants.set(this.listerChampsManquants());
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set(null);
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
