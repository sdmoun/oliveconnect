import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TypeAlerte } from '../../../core/models/enums';
import { Verger } from '../../../core/models/verger.model';
import { AlerteService } from '../../../core/services/alerte.service';
import { AuthService } from '../../../core/services/auth.service';
import { VergerService } from '../../../core/services/verger.service';

@Component({
  imports: [ReactiveFormsModule],
  selector: 'app-signaler-alerte',
  styleUrl: './signaler-alerte.scss',
  templateUrl: './signaler-alerte.html',
})
export class SignalerAlerte implements OnInit {
  private readonly fb = inject(FormBuilder);

  readonly vergers = signal<Verger[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly succes = signal(false);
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

  localiserAutomatiquement(): void {
    if (!navigator.geolocation) {
      this.erreur.set('La géolocalisation n’est pas disponible sur cet appareil.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (position) => {
        this.form.patchValue({
          longitude: position.coords.longitude,
          latitude: position.coords.latitude,
        });
        this.positionAcquise.set(true);
      },
      () => this.erreur.set('Impossible de récupérer votre position.'),
    );
  }

  soumettre(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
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
          this.succes.set(true);
          this.form.reset({ type: 'MATURITE_OPTIMALE' });
          setTimeout(() => this.router.navigate(['/accueil']), 1200);
        },
        error: () => {
          this.enCours.set(false);
          this.erreur.set('Impossible d’envoyer le signalement.');
        },
      });
  }
}
