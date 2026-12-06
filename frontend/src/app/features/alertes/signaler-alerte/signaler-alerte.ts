import { Component, OnInit, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { GeoPoint } from '../../../core/models/geo.model';
import { TypeAlerte } from '../../../core/models/enums';
import { Verger } from '../../../core/models/verger.model';
import { AlerteService } from '../../../core/services/alerte.service';
import { AuthService } from '../../../core/services/auth.service';
import { VergerService } from '../../../core/services/verger.service';
import { CarteSelectionPosition } from '../../../shared/carte-selection-position/carte-selection-position';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { ToastService } from '../../../core/services/toast.service';

@Component({
  imports: [ReactiveFormsModule, CarteSelectionPosition],
  selector: 'app-signaler-alerte',
  styleUrl: './signaler-alerte.scss',
  templateUrl: './signaler-alerte.html',
})
export class SignalerAlerte implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly toastService = inject(ToastService);
  private readonly carteSelection = viewChild(CarteSelectionPosition);

  readonly vergers = signal<Verger[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly positionAcquise = signal(false);

  readonly types: TypeAlerte[] = ['MATURITE_OPTIMALE', 'PLUIE', 'RAVAGEUR', 'AUTRE'];

  readonly form = this.fb.group({
    vergerId: ['', Validators.required],
    type: ['MATURITE_OPTIMALE' as TypeAlerte, Validators.required],
    description: ['', Validators.required],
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
    const agriculteurId = this.authService.utilisateur()?.id;
    this.vergerService.findAll({ agriculteurId }).subscribe((vergers) => this.vergers.set(vergers));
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
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez le verger, le type, la description et la position.');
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
