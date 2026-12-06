import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { LABELS_ROLE_UTILISATEUR, RoleUtilisateur } from '../../../core/models/enums';
import { Pressoir } from '../../../core/models/pressoir.model';
import { Utilisateur } from '../../../core/models/utilisateur.model';
import { AuthService } from '../../../core/services/auth.service';
import { PressoirService } from '../../../core/services/pressoir.service';
import { UtilisateurService } from '../../../core/services/utilisateur.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { ChampMotDePasse } from '../../../shared/champ-mot-de-passe/champ-mot-de-passe';

const ROLES_CREABLES: RoleUtilisateur[] = [
  'RESPONSABLE_COLLECTE',
  'CHEF_EQUIPE',
  'RESPONSABLE_LOGISTIQUE',
  'RESPONSABLE_PRESSOIR',
  'ADMINISTRATEUR',
];

@Component({
  imports: [ReactiveFormsModule, ChampMotDePasse],
  selector: 'app-gestion-comptes',
  styleUrl: './gestion-comptes.scss',
  templateUrl: './gestion-comptes.html',
})
export class GestionComptes implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);

  readonly comptes = signal<Utilisateur[]>([]);
  readonly demandesEnAttente = signal<Utilisateur[]>([]);
  readonly pressoirs = signal<Pressoir[]>([]);
  readonly erreur = signal<string | null>(null);

  readonly roleFiltre = signal<RoleUtilisateur | ''>('');
  readonly actifFiltre = signal<'' | 'true' | 'false'>('');

  readonly afficherFormulaireCreation = signal(false);
  readonly compteEnEditionId = signal<string | null>(null);
  readonly compteReinitId = signal<string | null>(null);

  readonly roles = ROLES_CREABLES;
  readonly tousLesRoles: RoleUtilisateur[] = ['AGRICULTEUR', ...ROLES_CREABLES];
  readonly labelsRole = LABELS_ROLE_UTILISATEUR;

  readonly formCreation = this.creerFormCompte(true);
  readonly formEdition = this.creerFormCompte(false);
  readonly formReinit = this.fb.group({
    nouveauMotDePasse: ['', [Validators.required, Validators.minLength(8)]],
  });

  constructor(
    private readonly utilisateurService: UtilisateurService,
    private readonly pressoirService: PressoirService,
  ) {}

  ngOnInit(): void {
    this.charger();
    this.chargerDemandes();
  }

  /**
   * Un pressoir = un compte : un pressoir déjà tenu par un AUTRE compte n'est pas
   * proposé (le compte en cours de modification garde le sien). Le backend refuse
   * de toute façon (409) ; ici on évite à l'administrateur une erreur prévisible.
   */
  pressoirPris(pressoir: Pressoir): boolean {
    return !!pressoir.responsablePressoirId && pressoir.responsablePressoirId !== this.compteEnEditionId();
  }

  responsableDe(pressoir: Pressoir): string {
    const compte = this.comptes().find((c) => c.id === pressoir.responsablePressoirId);
    return compte ? `${compte.prenom} ${compte.nom}` : 'un autre compte';
  }

  private chargerDemandes(): void {
    this.utilisateurService.demandesEnAttente().subscribe({
      next: (demandes) => this.demandesEnAttente.set(demandes),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger les demandes en attente.')),
    });
  }

  valider(demande: Utilisateur): void {
    this.erreur.set(null);
    this.utilisateurService.validerDemande(demande.id).subscribe({
      next: () => {
        this.chargerDemandes();
        this.charger();
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de valider cette demande.')),
    });
  }

  refuser(demande: Utilisateur): void {
    this.erreur.set(null);
    this.utilisateurService.refuserDemande(demande.id).subscribe({
      next: () => {
        this.chargerDemandes();
        this.charger();
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de refuser cette demande.')),
    });
  }

  estMonPropreCompte(compte: Utilisateur): boolean {
    return compte.id === this.authService.utilisateur()?.id;
  }

  charger(): void {
    // Rechargés avec les comptes : la référence pressoir → compte change à chaque création/modification.
    this.pressoirService.findAll().subscribe((pressoirs) => this.pressoirs.set(pressoirs));
    this.erreur.set(null);
    this.utilisateurService
      .findAll({
        role: this.roleFiltre() || undefined,
        actif: this.actifFiltre() === '' ? undefined : this.actifFiltre() === 'true',
      })
      .subscribe({
        next: (comptes) => this.comptes.set(comptes),
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger les comptes.')),
      });
  }

  surChangementRoleFiltre(event: Event): void {
    this.roleFiltre.set((event.target as HTMLSelectElement).value as RoleUtilisateur | '');
    this.charger();
  }

  surChangementActifFiltre(event: Event): void {
    this.actifFiltre.set((event.target as HTMLSelectElement).value as '' | 'true' | 'false');
    this.charger();
  }

  private creerFormCompte(avecMotDePasse: boolean) {
    const form = this.fb.group({
      nom: ['', Validators.required],
      prenom: ['', Validators.required],
      email: ['', [Validators.required, Validators.email]],
      motDePasse: ['', avecMotDePasse ? [Validators.required, Validators.minLength(8)] : []],
      telephone: [''],
      role: ['RESPONSABLE_COLLECTE' as RoleUtilisateur, Validators.required],
      pressoirId: [''],
    });
    form.get('role')!.valueChanges.subscribe((role) => this.ajusterValidationPressoir(form, role));
    return form;
  }

  private ajusterValidationPressoir(form: FormGroup, role: RoleUtilisateur | null): void {
    const pressoirIdControl = form.get('pressoirId')!;
    if (role === 'RESPONSABLE_PRESSOIR') {
      pressoirIdControl.setValidators([Validators.required]);
    } else {
      pressoirIdControl.setValue('');
      pressoirIdControl.setValidators([]);
    }
    pressoirIdControl.updateValueAndValidity();
  }

  basculerFormulaireCreation(): void {
    this.afficherFormulaireCreation.set(!this.afficherFormulaireCreation());
    this.erreur.set(null);
  }

  creer(): void {
    if (this.formCreation.invalid) {
      this.formCreation.markAllAsTouched();
      this.erreur.set('Corrigez les champs indiqués en rouge.');
      return;
    }
    this.erreur.set(null);
    const valeurs = this.formCreation.getRawValue();
    this.utilisateurService
      .create({
        nom: valeurs.nom!,
        prenom: valeurs.prenom!,
        email: valeurs.email!,
        motDePasse: valeurs.motDePasse!,
        telephone: valeurs.telephone || undefined,
        role: valeurs.role!,
        pressoirId: valeurs.pressoirId || undefined,
      })
      .subscribe({
        next: () => {
          this.formCreation.reset({ role: 'RESPONSABLE_COLLECTE', pressoirId: '' });
          this.afficherFormulaireCreation.set(false);
          this.charger();
        },
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de créer ce compte.')),
      });
  }

  ouvrirEdition(compte: Utilisateur): void {
    this.compteReinitId.set(null);
    this.erreur.set(null);
    this.compteEnEditionId.set(compte.id);
    this.formEdition.reset({
      nom: compte.nom,
      prenom: compte.prenom,
      email: compte.email,
      telephone: compte.telephone ?? '',
      role: compte.role,
      pressoirId: compte.profil?.pressoirId ?? '',
    });
  }

  fermerEdition(): void {
    this.compteEnEditionId.set(null);
  }

  enregistrerEdition(compte: Utilisateur): void {
    if (this.formEdition.invalid) {
      this.formEdition.markAllAsTouched();
      this.erreur.set('Renseignez le nom, le prénom, un email valide et le rôle.');
      return;
    }
    this.erreur.set(null);
    const valeurs = this.formEdition.getRawValue();
    this.utilisateurService
      .updateAdmin(compte.id, {
        nom: valeurs.nom!,
        prenom: valeurs.prenom!,
        telephone: valeurs.telephone || undefined,
        email: valeurs.email!,
        role: valeurs.role!,
        pressoirId: valeurs.pressoirId || undefined,
      })
      .subscribe({
        next: () => {
          this.compteEnEditionId.set(null);
          this.charger();
        },
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de modifier ce compte.')),
      });
  }

  basculerActif(compte: Utilisateur): void {
    this.erreur.set(null);
    const appel = compte.actif
      ? this.utilisateurService.desactiver(compte.id)
      : this.utilisateurService.activer(compte.id);
    appel.subscribe({
      next: () => this.charger(),
      error: (err) =>
        this.erreur.set(
          messageErreurHttp(err, compte.actif ? 'Impossible de désactiver ce compte.' : 'Impossible d’activer ce compte.'),
        ),
    });
  }

  ouvrirReinitialisation(compte: Utilisateur): void {
    this.compteEnEditionId.set(null);
    this.erreur.set(null);
    this.compteReinitId.set(compte.id);
    this.formReinit.reset();
  }

  fermerReinitialisation(): void {
    this.compteReinitId.set(null);
  }

  reinitialiserMotDePasse(compte: Utilisateur): void {
    if (this.formReinit.invalid) {
      this.formReinit.markAllAsTouched();
      this.erreur.set('Corrigez les champs indiqués en rouge.');
      return;
    }
    this.erreur.set(null);
    this.utilisateurService
      .reinitialiserMotDePasse(compte.id, { nouveauMotDePasse: this.formReinit.getRawValue().nouveauMotDePasse! })
      .subscribe({
        next: () => {
          this.compteReinitId.set(null);
          this.charger();
        },
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de réinitialiser le mot de passe.')),
      });
  }
}
