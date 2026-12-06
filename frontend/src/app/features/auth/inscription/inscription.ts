import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { ChampMotDePasse } from '../../../shared/champ-mot-de-passe/champ-mot-de-passe';

@Component({
  imports: [ReactiveFormsModule, RouterLink, ChampMotDePasse],
  selector: 'app-inscription',
  styleUrl: './inscription.scss',
  templateUrl: './inscription.html',
})
export class Inscription {
  private readonly fb = inject(FormBuilder);

  readonly erreur = signal<string | null>(null);
  readonly enCours = signal(false);
  readonly demandeEnvoyee = signal(false);

  readonly form = this.fb.group({
    nom: ['', Validators.required],
    prenom: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', [Validators.required, Validators.minLength(8)]],
    telephone: [''],
    cin: [''],
    adresse: [''],
  });

  constructor(private readonly authService: AuthService) {}

  soumettre(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Corrigez les champs indiqués en rouge.');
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
          this.demandeEnvoyee.set(true);
        },
        error: (err) => {
          this.enCours.set(false);
          this.erreur.set(messageErreurHttp(err, 'Impossible de créer le compte.'));
        },
      });
  }
}
