import { CentreAide } from './features/aide/centre-aide/centre-aide';
import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { roleGuard } from './core/guards/role.guard';
import { Login } from './features/auth/login/login';
import { Inscription } from './features/auth/inscription/inscription';
import { Accueil } from './features/accueil/accueil';
import { MonProfil } from './features/profil/mon-profil/mon-profil';
import { CarteVergers } from './features/vergers/carte-vergers/carte-vergers';
import { ListeVergers } from './features/vergers/liste-vergers/liste-vergers';
import { NouveauVerger } from './features/vergers/nouveau-verger/nouveau-verger';
import { DetailVergerComponent } from './features/vergers/detail-verger/detail-verger';
import { SignalerAlerte } from './features/alertes/signaler-alerte/signaler-alerte';
import { ListeAlertes } from './features/alertes/liste-alertes/liste-alertes';
import { DeclarerRecolte } from './features/recoltes/declarer-recolte/declarer-recolte';
import { MesRecoltes } from './features/recoltes/mes-recoltes/mes-recoltes';
import { ValidationRecoltes } from './features/recoltes/validation-recoltes/validation-recoltes';
import { ListeRessources } from './features/ressources/liste-ressources/liste-ressources';
import { PlanifierTournee } from './features/tournees/planifier-tournee/planifier-tournee';
import { MesTournees } from './features/tournees/mes-tournees/mes-tournees';
import { ListeTournees } from './features/tournees/liste-tournees/liste-tournees';
import { ReceptionsPressoir } from './features/pressoir/receptions-pressoir/receptions-pressoir';
import { TableauDeBord } from './features/dashboard/tableau-de-bord/tableau-de-bord';
import { GestionComptes } from './features/admin/gestion-comptes/gestion-comptes';
import { Imports } from './features/admin/imports/imports';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'carte' },
  { path: 'connexion', component: Login },
  { path: 'inscription', component: Inscription },
  { path: 'carte', component: CarteVergers },
  // Aide en ligne : publique, comme la carte (un visiteur peut aussi en avoir besoin).
  { path: 'aide', component: CentreAide },
  { path: 'accueil', component: Accueil, canActivate: [authGuard] },
  { path: 'profil', component: MonProfil, canActivate: [authGuard] },

  {
    path: 'vergers',
    component: ListeVergers,
    canActivate: [roleGuard(['AGRICULTEUR', 'RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'])],
  },
  {
    path: 'vergers/nouveau',
    component: NouveauVerger,
    canActivate: [roleGuard(['AGRICULTEUR', 'ADMINISTRATEUR'])],
  },
  {
    path: 'vergers/:id',
    component: DetailVergerComponent,
    canActivate: [roleGuard(['AGRICULTEUR', 'RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'])],
  },

  {
    path: 'alertes/signaler',
    component: SignalerAlerte,
    canActivate: [roleGuard(['AGRICULTEUR'])],
  },
  {
    path: 'alertes',
    component: ListeAlertes,
    canActivate: [roleGuard(['RESPONSABLE_COLLECTE', 'CHEF_EQUIPE', 'ADMINISTRATEUR'])],
  },

  {
    path: 'recoltes/declarer',
    component: DeclarerRecolte,
    canActivate: [roleGuard(['AGRICULTEUR'])],
  },
  {
    path: 'recoltes/mes-recoltes',
    component: MesRecoltes,
    canActivate: [roleGuard(['AGRICULTEUR'])],
  },
  {
    path: 'recoltes/validation',
    component: ValidationRecoltes,
    canActivate: [roleGuard(['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'])],
  },

  {
    path: 'ressources',
    component: ListeRessources,
    canActivate: [roleGuard(['RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'])],
  },

  {
    path: 'tournees/planifier',
    component: PlanifierTournee,
    canActivate: [roleGuard(['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'])],
  },
  {
    // Même écran que la planification, en mode modification (rôles = @PreAuthorize de PUT /api/tournees/{id}).
    path: 'tournees/:id/modifier',
    component: PlanifierTournee,
    canActivate: [roleGuard(['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'])],
  },
  {
    path: 'tournees/mes-tournees',
    component: MesTournees,
    canActivate: [roleGuard(['CHEF_EQUIPE'])],
  },
  {
    path: 'tournees',
    component: ListeTournees,
    canActivate: [roleGuard(['RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE', 'ADMINISTRATEUR'])],
  },

  {
    path: 'pressoir/receptions',
    component: ReceptionsPressoir,
    canActivate: [roleGuard(['RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'])],
  },

  {
    path: 'dashboard',
    component: TableauDeBord,
    canActivate: [roleGuard(['RESPONSABLE_COLLECTE', 'RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'])],
  },

  {
    path: 'admin/comptes',
    component: GestionComptes,
    canActivate: [roleGuard(['ADMINISTRATEUR'])],
  },

  {
    path: 'admin/imports',
    component: Imports,
    canActivate: [roleGuard(['ADMINISTRATEUR'])],
  },

  { path: '**', redirectTo: 'carte' },
];
