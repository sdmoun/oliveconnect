import { Component, DestroyRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { Icone } from '../../../shared/icone/icone';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { GeoPoint } from '../../../core/models/geo.model';
import { LABELS_TYPE_ALERTE, TypeAlerte } from '../../../core/models/enums';
import { Verger } from '../../../core/models/verger.model';
import { AlerteService } from '../../../core/services/alerte.service';
import { AuthService } from '../../../core/services/auth.service';
import { VergerService } from '../../../core/services/verger.service';
import { CarteSelectionPosition } from '../../../shared/carte-selection-position/carte-selection-position';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { ToastService } from '../../../core/services/toast.service';

@Component({
  imports: [Icone, ReactiveFormsModule, CarteSelectionPosition],
  selector: 'app-signaler-alerte',
  styleUrl: './signaler-alerte.scss',
  templateUrl: './signaler-alerte.html',
})
export class SignalerAlerte implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly toastService = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly carteSelection = viewChild(CarteSelectionPosition);

  readonly vergers = signal<Verger[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly positionAcquise = signal(false);
  /** Vrai après un premier clic sur « Envoyer » : on montre alors les champs manquants. */
  readonly tentativeEnvoi = signal(false);
  /** Champs encore incomplets, nommés en clair (mis à jour pendant la saisie). */
  readonly champsManquants = signal<string[]>([]);

  readonly labelsType = LABELS_TYPE_ALERTE;
  readonly types: TypeAlerte[] = ['MATURITE_OPTIMALE', 'PLUIE', 'RAVAGEUR', 'AUTRE'];

  readonly form = this.fb.group({
    vergerId: ['', Validators.required],
    type: ['MATURITE_OPTIMALE' as TypeAlerte, Validators.required],
    // pattern(/\S/) : une description faite uniquement d'espaces est refusée (comme @NotBlank côté backend).
    description: ['', [Validators.required, Validators.pattern(/\S/)]],
    longitude: [null as number | null, Validators.required],
    latitude: [null as number | null, Validators.required],
  });

  constructor(
    private readonly vergerService: VergerService,
    private readonly alerteService: AlerteService,
    private readonly authService: AuthService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    // Le résumé « Il manque : … » se met à jour à chaque saisie : un champ rempli en disparaît.
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (this.tentativeEnvoi()) {
        this.champsManquants.set(this.listerChampsManquants());
      }
    });
    const agriculteurId = this.authService.utilisateur()?.id;
    this.vergerService.findAll({ agriculteurId }).subscribe((vergers) => this.vergers.set(vergers));
  }

  /** Message rouge sous un champ : seulement après une tentative d'envoi ou si le champ a été visité. */
  champEnErreur(nom: 'vergerId' | 'type' | 'description'): boolean {
    const controle = this.form.controls[nom];
    return controle.invalid && (controle.touched || this.tentativeEnvoi());
  }

  positionEnErreur(): boolean {
    const { longitude, latitude } = this.form.controls;
    return this.tentativeEnvoi() && (longitude.invalid || latitude.invalid);
  }

  private listerChampsManquants(): string[] {
    const c = this.form.controls;
    const manquants: string[] = [];
    if (c.vergerId.invalid) {
      manquants.push('le verger concerné');
    }
    if (c.type.invalid) {
      manquants.push('le type de signalement');
    }
    if (c.description.invalid) {
      manquants.push('la description');
    }
    if (c.longitude.invalid || c.latitude.invalid) {
      manquants.push('la position du problème');
    }
    return manquants;
  }

  /** « a », « a et b », « a, b et c ». */
  formaterListe(elements: string[]): string {
    return elements.length <= 1
      ? (elements[0] ?? '')
      : elements.slice(0, -1).join(', ') + ' et ' + elements[elements.length - 1];
  }

  surPositionChoisie(point: GeoPoint): void {
    this.form.patchValue({ longitude: point.longitude, latitude: point.latitude });
    this.positionAcquise.set(true);
  }

  localiserAutomatiquement(): void {
    if (!navigator.geolocation) {
      this.erreur.set('La géolocalisation n’est pas disponible sur cet appareil.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (position) => {
        const point: GeoPoint = { longitude: position.coords.longitude, latitude: position.coords.latitude };
        this.form.patchValue({ longitude: point.longitude, latitude: point.latitude });
        this.positionAcquise.set(true);
        this.carteSelection()?.definirPosition(point);
      },
      () => this.erreur.set('Impossible de récupérer votre position.'),
    );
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
    this.alerteService
      .signaler({
        vergerId: valeurs.vergerId!,
        type: valeurs.type!,
        description: valeurs.description!,
        geolocalisation: { longitude: valeurs.longitude!, latitude: valeurs.latitude! },
      })
      .subscribe({
        next: () => {
          this.enCours.set(false);
          // Message éphémère pour l'agriculteur ; la coopérative, elle, reçoit une
          // notification stockée (AlerteVergerService.signaler côté backend).
          this.toastService.afficher('Votre signalement a bien été transmis à la coopérative.');
          this.tentativeEnvoi.set(false);
          this.form.reset({ type: 'MATURITE_OPTIMALE' });
          this.router.navigate(['/accueil']);
        },
        error: (err) => {
          this.enCours.set(false);
          this.erreur.set(messageErreurHttp(err, 'Impossible d’envoyer le signalement.'));
        },
      });
  }
}
