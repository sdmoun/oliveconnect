import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { LABELS_ROLE_UTILISATEUR, RoleUtilisateur } from '../../core/models/enums';
import { AuthService } from '../../core/services/auth.service';
import { Icone } from '../../shared/icone/icone';

interface Lien {
  libelle: string;
  route: string;
  icone: string;
  /** Mêmes rôles que le roleGuard de la route (app.routes.ts) — le lien n'apparaît que si la route est autorisée. */
  roles?: RoleUtilisateur[];
}

interface Rubrique {
  titre: string;
  liens: Lien[];
}

const RUBRIQUES: Rubrique[] = [
  {
    titre: 'Général',
    liens: [
      { libelle: 'Accueil', route: '/accueil', icone: 'accueil' },
      { libelle: 'Carte des vergers', route: '/carte', icone: 'carte' },
    ],
  },
  {
    titre: 'Mon exploitation',
    liens: [
      { libelle: 'Mes vergers', route: '/vergers', icone: 'verger', roles: ['AGRICULTEUR'] },
      { libelle: 'Mes récoltes', route: '/recoltes/mes-recoltes', icone: 'recolte', roles: ['AGRICULTEUR'] },
      { libelle: 'Déclarer une récolte', route: '/recoltes/declarer', icone: 'planifier', roles: ['AGRICULTEUR'] },
      { libelle: 'Signaler un problème', route: '/alertes/signaler', icone: 'signaler', roles: ['AGRICULTEUR'] },
    ],
  },
  {
    titre: 'Collecte',
    liens: [
      {
        libelle: 'File de collecte',
        route: '/recoltes/validation',
        icone: 'validation',
        roles: ['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'],
      },
      { libelle: 'Alertes terrain', route: '/alertes', icone: 'alerte', roles: ['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'] },
      {
        libelle: 'Planifier une tournée',
        route: '/tournees/planifier',
        icone: 'planifier',
        roles: ['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'],
      },
      {
        libelle: 'Tournées',
        route: '/tournees',
        icone: 'tournee',
        roles: ['RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE', 'ADMINISTRATEUR'],
      },
      { libelle: 'Mes tournées', route: '/tournees/mes-tournees', icone: 'tournee', roles: ['CHEF_EQUIPE'] },
    ],
  },
  {
    titre: 'Logistique',
    liens: [
      {
        libelle: 'Ressources',
        route: '/ressources',
        icone: 'ressource',
        roles: ['RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'],
      },
      {
        libelle: 'Réceptions pressoir',
        route: '/pressoir/receptions',
        icone: 'pressoir',
        roles: ['RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'],
      },
    ],
  },
  {
    titre: 'Pilotage',
    liens: [
      {
        libelle: 'Tableau de bord',
        route: '/dashboard',
        icone: 'tableau',
        roles: ['RESPONSABLE_COLLECTE', 'RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'],
      },
    ],
  },
  {
    titre: 'Administration',
    liens: [
      { libelle: 'Comptes', route: '/admin/comptes', icone: 'comptes', roles: ['ADMINISTRATEUR'] },
      { libelle: 'Imports de données', route: '/admin/imports', icone: 'imports', roles: ['ADMINISTRATEUR'] },
    ],
  },
];

/** Navigation principale d'un utilisateur connecté, groupée par rubriques et filtrée selon son rôle. */
@Component({
  imports: [RouterLink, RouterLinkActive, Icone],
  selector: 'app-barre-laterale',
  styleUrl: './barre-laterale.scss',
  templateUrl: './barre-laterale.html',
  host: { '[class.ouverte]': 'ouverte()' },
})
export class BarreLaterale {
  private readonly authService = inject(AuthService);

  /** Sur petit écran, la barre est un panneau qui s'ouvre par-dessus le contenu. */
  readonly ouverte = input(false);
  readonly fermer = output<void>();

  readonly utilisateur = this.authService.utilisateur;
  readonly libelleRole = computed(() => {
    const role = this.authService.role();
    return role ? LABELS_ROLE_UTILISATEUR[role] : '';
  });
  readonly initiales = computed(() => {
    const u = this.utilisateur();
    return u ? `${u.prenom?.[0] ?? ''}${u.nom?.[0] ?? ''}`.toUpperCase() : '';
  });

  readonly rubriques = computed(() =>
    RUBRIQUES.map((rubrique) => ({
      ...rubrique,
      liens: rubrique.liens.filter((lien) => !lien.roles || this.authService.hasAnyRole(lien.roles)),
    })).filter((rubrique) => rubrique.liens.length > 0),
  );

  deconnexion(): void {
    this.authService.logout();
  }
}
