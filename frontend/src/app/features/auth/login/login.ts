import { Component, inject, signal } from '@angular/core';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { ChampMotDePasse } from '../../../shared/champ-mot-de-passe/champ-mot-de-passe';

@Component({
  imports: [ReactiveFormsModule, RouterLink, ChampMotDePasse],
  selector: 'app-login',
  styleUrl: './login.scss',
  templateUrl: './login.html',
})
export class Login {
  private readonly fb = inject(FormBuilder);

  readonly erreur = signal<string | null>(null);
  readonly enCours = signal(false);

  readonly form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', Validators.required],
  });

  constructor(
    private readonly authService: AuthService,
    private readonly router: Router,
  ) {}

  soumettre(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez un email valide et votre mot de passe.');
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);
    const { email, motDePasse } = this.form.getRawValue();
    this.authService.login({ email: email!, motDePasse: motDePasse! }).subscribe({
      next: () => {
        this.enCours.set(false);
        this.router.navigate(['/accueil']);
      },
      error: (err) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurHttp(err, 'Email ou mot de passe incorrect.'));
      },
    });
  }
}
