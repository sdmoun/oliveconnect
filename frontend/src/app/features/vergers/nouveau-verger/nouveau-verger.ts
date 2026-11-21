import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { VergerService } from '../../../core/services/verger.service';

@Component({
  imports: [ReactiveFormsModule],
  selector: 'app-nouveau-verger',
  styleUrl: './nouveau-verger.scss',
  templateUrl: './nouveau-verger.html',
})
export class NouveauVerger {
  private readonly fb = inject(FormBuilder);

  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly positionAcquise = signal(false);

  readonly form = this.fb.group({
    nom: ['', Validators.required],
    superficie: [1, [Validators.required, Validators.min(0.1)]],
    longitude: [null as number | null, Validators.required],
    latitude: [null as number | null, Validators.required],
  });

  constructor(
    private readonly vergerService: VergerService,
    private readonly router: Router,
  ) {}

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
    this.vergerService
      .create({
        nom: valeurs.nom!,
        superficie: valeurs.superficie!,
        localisation: { longitude: valeurs.longitude!, latitude: valeurs.latitude! },
      })
      .subscribe({
        next: () => {
          this.enCours.set(false);
          this.router.navigate(['/vergers']);
        },
        error: () => {
          this.enCours.set(false);
          this.erreur.set('Impossible de créer le verger.');
        },
      });
  }
}
