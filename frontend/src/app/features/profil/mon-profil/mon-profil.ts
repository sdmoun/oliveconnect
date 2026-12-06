import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Utilisateur } from '../../../core/models/utilisateur.model';
import { UtilisateurService } from '../../../core/services/utilisateur.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { ChampMotDePasse } from '../../../shared/champ-mot-de-passe/champ-mot-de-passe';

@Component({
  imports: [CommonModule, ReactiveFormsModule, ChampMotDePasse],
  selector: 'app-mon-profil',
  styleUrl: './mon-profil.scss',
  templateUrl: './mon-profil.html',
})
export class MonProfil implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly utilisateurService = inject(UtilisateurService);

  readonly utilisateur = signal<Utilisateur | null>(null);
  readonly erreurProfil = signal<string | null>(null);
  readonly succesProfil = signal(false);
  readonly erreurMotDePasse = signal<string | null>(null);
  readonly succesMotDePasse = signal(false);

  /** cin/adresse ne sont pas affichés (hors périmètre de cet écran) mais réémis tels quels pour ne pas les effacer. */
  private cinActuel?: string;
  private adresseActuelle?: string;

  readonly formProfil = this.fb.group({
    nom: ['', Validators.required],
    prenom: ['', Validators.required],
    telephone: [''],
  });

  readonly formMotDePasse = this.fb.group({
    ancienMotDePasse: ['', Validators.required],
    nouveauMotDePasse: ['', [Validators.required, Validators.minLength(8)]],
  });

  ngOnInit(): void {
    this.utilisateurService.moi().subscribe((utilisateur) => {
      this.utilisateur.set(utilisateur);
      this.cinActuel = utilisateur.profil?.cin;
      this.adresseActuelle = utilisateur.profil?.adresse;
      this.formProfil.patchValue({
        nom: utilisateur.nom,
        prenom: utilisateur.prenom,
        telephone: utilisateur.telephone ?? '',
      });
    });
  }

  enregistrerProfil(): void {
    if (this.formProfil.invalid) {
      this.formProfil.markAllAsTouched();
      this.erreurProfil.set('Le nom et le prénom sont obligatoires.');
      return;
    }
    this.erreurProfil.set(null);
    this.succesProfil.set(false);
    const valeurs = this.formProfil.getRawValue();
    this.utilisateurService
      .modifierMonProfil({
        nom: valeurs.nom!,
        prenom: valeurs.prenom!,
        telephone: valeurs.telephone || undefined,
        cin: this.cinActuel,
        adresse: this.adresseActuelle,
      })
      .subscribe({
        next: (utilisateur) => {
          this.utilisateur.set(utilisateur);
          this.succesProfil.set(true);
        },
        error: (err) => this.erreurProfil.set(messageErreurHttp(err, 'Impossible de mettre à jour le profil.')),
      });
  }

  changerMotDePasse(): void {
    if (this.formMotDePasse.invalid) {
      this.formMotDePasse.markAllAsTouched();
      this.erreurMotDePasse.set('Renseignez l’ancien mot de passe et un nouveau d’au moins 8 caractères.');
      return;
    }
    this.erreurMotDePasse.set(null);
    this.succesMotDePasse.set(false);
    const valeurs = this.formMotDePasse.getRawValue();
    this.utilisateurService
      .changerMonMotDePasse({
        ancienMotDePasse: valeurs.ancienMotDePasse!,
        nouveauMotDePasse: valeurs.nouveauMotDePasse!,
      })
      .subscribe({
        next: () => {
          this.succesMotDePasse.set(true);
          this.formMotDePasse.reset();
        },
        error: (err) => {
          this.erreurMotDePasse.set(messageErreurHttp(err, 'Impossible de changer le mot de passe.'));
        },
      });
  }
}
