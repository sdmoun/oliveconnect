import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [ReactiveFormsModule, RouterLink],
  selector: 'app-inscription',
  styleUrl: './inscription.scss',
  templateUrl: './inscription.html',
})
export class Inscription {
  private readonly fb = inject(FormBuilder);

  readonly erreur = signal<string | null>(null);
  readonly enCours = signal(false);

  readonly form = this.fb.group({
    nom: ['', Validators.required],
    prenom: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', [Validators.required, Validators.minLength(8)]],
    telephone: [''],
    cin: [''],
    adresse: [''],
  });

  constructor(
    private readonly authService: AuthService,
    private readonly router: Router,
  ) {}

  soumettre(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez le nom, le prénom, un email valide et un mot de passe d’au moins 8 caractères.');
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);
    const valeurs = this.form.getRawValue();
    this.authService
      .inscription({
        nom: valeurs.nom!,
        prenom: valeurs.prenom!,
        email: valeurs.email!,
        motDePasse: valeurs.motDePasse!,
        telephone: valeurs.telephone ?? undefined,
        cin: valeurs.cin ?? undefined,
        adresse: valeurs.adresse ?? undefined,
      })
      .subscribe({
        next: () => {
          this.enCours.set(false);
          this.router.navigate(['/accueil']);
        },
        error: (err) => {
          this.enCours.set(false);
          this.erreur.set(messageErreurHttp(err, 'Impossible de créer le compte.'));
        },
      });
  }
}
