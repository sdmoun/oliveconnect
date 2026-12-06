import { RoleUtilisateur } from '../models/enums';

/**
 * Aide en ligne (sujet §III.1 : « pages d'aide contextuelles et visite guidée
 * proposée aux nouveaux utilisateurs »).
 *
 * Contenu statique, livré avec le frontend : il change avec les écrans, pas
 * avec les données, donc il n'a pas sa place en base. Une fiche décrit UN
 * écran (route) pour un public donné ; le panneau d'aide affiche la fiche de
 * l'écran courant (aide contextuelle), la page /aide les affiche toutes.
 */

/** Public d'une fiche : un rôle, ou le visiteur non connecté. */
export type Public = RoleUtilisateur | 'VISITEUR';

export interface SectionAide {
  titre: string;
  points: string[];
}

export interface FicheAide {
  id: string;
  /** Route Angular, avec « :param » pour un segment variable (ex. /vergers/:id). */
  route: string;
  titre: string;
  /** Absent : la fiche vaut pour tous les publics. */
  publics?: Public[];
  resume: string;
  sections: SectionAide[];
}

const PERSONNEL_COLLECTE: Public[] = ['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'];
const CONNECTES: Public[] = [
  'AGRICULTEUR',
  'RESPONSABLE_COLLECTE',
  'CHEF_EQUIPE',
  'RESPONSABLE_LOGISTIQUE',
  'RESPONSABLE_PRESSOIR',
  'ADMINISTRATEUR',
];

export const FICHES_AIDE: FicheAide[] = [
  // ---------------------------------------------------------------- Public
  {
    id: 'carte-visiteur',
    route: '/carte',
    titre: 'Carte des vergers',
    publics: ['VISITEUR'],
    resume: 'La carte publique montre les vergers de la coopérative et leur état de maturité.',
    sections: [
      {
        titre: 'Lire la carte',
        points: [
          'Chaque repère est un verger ; sa couleur indique son état (en attente, maturité optimale, en cours de récolte, récolté).',
          'Touchez ou cliquez un repère pour voir le nom du verger, sa variété et son niveau de maturité.',
          'Les boutons + et − zooment ; sur téléphone, pincez avec deux doigts.',
        ],
      },
      {
        titre: 'Vous êtes agriculteur ?',
        points: ['Utilisez « Créer un compte » : la coopérative valide votre demande, puis vous pouvez vous connecter.'],
      },
    ],
  },
  {
    id: 'connexion',
    route: '/connexion',
    titre: 'Se connecter',
    resume: 'Connectez-vous avec l’email et le mot de passe de votre compte.',
    sections: [
      {
        titre: 'Problèmes fréquents',
        points: [
          '« Compte en attente » : votre inscription n’a pas encore été validée par la coopérative.',
          'Mot de passe oublié : demandez à l’administrateur de la coopérative de le réinitialiser.',
          'L’icône en forme d’œil affiche le mot de passe pour vérifier la saisie.',
        ],
      },
    ],
  },
  {
    id: 'inscription',
    route: '/inscription',
    titre: 'Créer un compte agriculteur',
    resume: 'L’inscription en ligne est réservée aux agriculteurs adhérents ; le personnel reçoit son compte de l’administrateur.',
    sections: [
      {
        titre: 'Étapes',
        points: [
          'Remplissez vos nom, prénom, email, mot de passe (8 caractères au moins), CIN et adresse.',
          'Votre demande part à la coopérative : vous ne pouvez pas vous connecter tant qu’elle n’est pas validée.',
          'Vous recevez la décision par la coopérative ; une fois validé, connectez-vous avec votre email.',
        ],
      },
    ],
  },

  // ---------------------------------------------------------------- Commun aux connectés
  {
    id: 'accueil',
    route: '/accueil',
    titre: 'Accueil',
    publics: CONNECTES,
    resume: 'Raccourcis vers les écrans de votre rôle.',
    sections: [
      {
        titre: 'Se repérer',
        points: [
          'Le menu de gauche (bouton ☰ sur téléphone) liste tous vos écrans, groupés par rubrique.',
          'La cloche en haut à droite affiche vos notifications ; le chiffre rouge compte celles non lues.',
          'Le bouton « ? » ouvre l’aide de l’écran où vous êtes, à tout moment.',
        ],
      },
    ],
  },
  {
    id: 'profil',
    route: '/profil',
    titre: 'Mon profil',
    publics: CONNECTES,
    resume: 'Vos coordonnées et votre mot de passe.',
    sections: [
      {
        titre: 'Ce que vous pouvez modifier',
        points: [
          'Nom, prénom et téléphone. L’email et le rôle ne sont modifiables que par l’administrateur.',
          'Mot de passe : donnez l’ancien puis le nouveau (8 caractères au moins).',
        ],
      },
    ],
  },
  {
    id: 'carte-agriculteur',
    route: '/carte',
    titre: 'Carte des vergers',
    publics: ['AGRICULTEUR', 'CHEF_EQUIPE', 'RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_PRESSOIR'],
    resume: 'Tous les vergers de la coopérative et leur état de maturité.',
    sections: [
      {
        titre: 'Lire la carte',
        points: [
          'La couleur d’un repère indique l’état du verger : en attente, maturité optimale, en cours de récolte, récolté, problème signalé.',
          'Touchez un repère pour voir la variété, le niveau de maturité et la date de la dernière mesure.',
        ],
      },
    ],
  },
  {
    id: 'carte-collecte',
    route: '/carte',
    titre: 'Carte des vergers et des alertes',
    publics: PERSONNEL_COLLECTE,
    resume: 'Vergers et alertes terrain sur une même carte, pour décider où collecter en priorité.',
    sections: [
      {
        titre: 'Lire la carte',
        points: [
          'La couleur d’un repère indique l’état du verger ; « maturité optimale » signale un verger prêt à récolter.',
          'Les alertes ouvertes (pluie, ravageur…) apparaissent aussi : vous seul les voyez, jamais le public.',
          'Utilisez la recherche de proximité pour trouver les vergers autour d’un point (ex. dans un rayon de 5 km).',
        ],
      },
    ],
  },

  // ---------------------------------------------------------------- Agriculteur
  {
    id: 'vergers',
    route: '/vergers',
    titre: 'Mes vergers',
    publics: ['AGRICULTEUR'],
    resume: 'La liste de vos vergers, avec leur état et leur maturité.',
    sections: [
      {
        titre: 'Actions',
        points: [
          '« Nouveau verger » : déclarez un verger, ses parcelles et sa position.',
          '« Voir le détail » : parcelles, dernières mesures de maturité et relevés météo du verger.',
        ],
      },
    ],
  },
  {
    id: 'verger-nouveau',
    route: '/vergers/nouveau',
    titre: 'Déclarer un verger',
    publics: ['AGRICULTEUR'],
    resume: 'Décrivez le verger et placez-le sur la carte ; la coopérative le vérifie avant de l’activer.',
    sections: [
      {
        titre: 'Remplir le formulaire',
        points: [
          'Nom et superficie (en hectares).',
          'Localisation : touchez la carte à l’endroit du verger, ou « Utiliser ma position actuelle » si vous y êtes.',
          'Parcelles : au moins une, avec sa superficie, son nombre d’arbres et sa variété d’olive.',
        ],
      },
    ],
  },
  {
    id: 'verger-detail',
    route: '/vergers/:id',
    titre: 'Détail d’un verger',
    publics: ['AGRICULTEUR', 'RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'],
    resume: 'Tout ce que la coopérative sait d’un verger.',
    sections: [
      {
        titre: 'Ce que vous voyez',
        points: [
          'Les parcelles (superficie, arbres, variété).',
          'Les 10 dernières mesures de maturité, envoyées par les capteurs (en %).',
          'Les 10 derniers relevés météo : température, pluie, humidité. Une forte pluie annoncée peut justifier de reporter une récolte.',
        ],
      },
    ],
  },
  {
    id: 'recolte-declarer',
    route: '/recoltes/declarer',
    titre: 'Déclarer une récolte',
    publics: ['AGRICULTEUR'],
    resume: 'Demandez à la coopérative de venir récolter un verger.',
    sections: [
      {
        titre: 'Remplir le formulaire',
        points: [
          'Choisissez le verger, la date souhaitée et la quantité estimée (en kg).',
          'Type « Planifiée » : récolte prévue ; « Urgente » : à faire vite (pluie annoncée, ravageurs…).',
        ],
      },
      {
        titre: 'Et ensuite ?',
        points: [
          'Demandée → Validée par la coopérative → Planifiée dans une tournée → En cours → Terminée.',
          'Une notification vous prévient à chaque étape ; suivez l’état dans « Mes récoltes ».',
        ],
      },
    ],
  },
  {
    id: 'mes-recoltes',
    route: '/recoltes/mes-recoltes',
    titre: 'Mes récoltes',
    publics: ['AGRICULTEUR'],
    resume: 'Toutes vos demandes de récolte et leur avancement.',
    sections: [
      {
        titre: 'Les statuts',
        points: [
          'Demandée : en attente de validation par la coopérative.',
          'Validée : acceptée, en attente d’une tournée. Planifiée : une équipe viendra à la date prévue.',
          'En cours, puis Terminée : la quantité récoltée réelle s’affiche dans « Détails ».',
          'Annulée : la récolte ne sera pas faite.',
        ],
      },
      {
        titre: 'Actions',
        points: [
          '« Détails » : toutes les informations de la demande.',
          '« Annuler » : possible tant que la récolte n’est pas en cours.',
        ],
      },
    ],
  },
  {
    id: 'alerte-signaler',
    route: '/alertes/signaler',
    titre: 'Signaler un problème ou une maturité',
    publics: ['AGRICULTEUR'],
    resume: 'Prévenez la coopérative : elle vous proposera une solution adaptée.',
    sections: [
      {
        titre: 'Remplir le formulaire',
        points: [
          'Choisissez le verger et le type : pluie, ravageur, maturité optimale ou autre.',
          'Décrivez en une phrase ce que vous observez.',
          'Position : touchez la carte, ou « Utiliser ma position actuelle » si vous êtes au verger.',
        ],
      },
      {
        titre: 'Et ensuite ?',
        points: ['Le responsable de collecte reçoit l’alerte et peut reporter ou avancer une récolte ; vous êtes notifié de sa décision.'],
      },
    ],
  },

  // ---------------------------------------------------------------- Collecte
  {
    id: 'validation',
    route: '/recoltes/validation',
    titre: 'File de collecte',
    publics: PERSONNEL_COLLECTE,
    resume: 'Les récoltes déclarées par les agriculteurs, en attente de votre validation.',
    sections: [
      {
        titre: 'Traiter la file',
        points: [
          'Les urgentes sont en tête, puis les autres par date souhaitée.',
          'Valider une récolte la rend disponible pour une tournée ; l’agriculteur est notifié.',
        ],
      },
    ],
  },
  {
    id: 'alertes',
    route: '/alertes',
    titre: 'Alertes terrain',
    publics: PERSONNEL_COLLECTE,
    resume: 'Les problèmes signalés par les agriculteurs, avec une solution proposée.',
    sections: [
      {
        titre: 'Traiter une alerte',
        points: [
          'Chaque alerte ouverte affiche une « solution proposée » (ex. reporter la récolte en cas de pluie, récolte anticipée en cas de ravageurs).',
          'Le bouton de la solution ouvre directement l’action utile (modifier la tournée, inviter l’agriculteur à déclarer une récolte).',
          '« Marquer traitée » une fois le problème réglé ; « Ignorer » s’il n’y a rien à faire.',
        ],
      },
    ],
  },
  {
    id: 'tournee-planifier',
    route: '/tournees/planifier',
    titre: 'Planifier une tournée',
    publics: PERSONNEL_COLLECTE,
    resume: 'Une tournée = une date, un chef d’équipe, des récoltes à collecter et des ressources.',
    sections: [
      {
        titre: 'Dans l’ordre',
        points: [
          'Choisissez d’abord la date : les ressources s’affichent selon leur disponibilité ce jour-là.',
          'Choisissez le chef d’équipe, puis cochez les récoltes validées à inclure.',
          'Cochez les ressources : les grisées sont déjà prises ou en panne ce jour-là.',
        ],
      },
      {
        titre: 'Capacité des pressoirs',
        points: ['Si les pressoirs ne peuvent pas tout recevoir ce jour-là, un message vous le dit : retirez des récoltes ou changez de date.'],
      },
    ],
  },
  {
    id: 'tournee-modifier',
    route: '/tournees/:id/modifier',
    titre: 'Modifier une tournée',
    publics: PERSONNEL_COLLECTE,
    resume: 'Changer le chef d’équipe, les récoltes ou les ressources d’une tournée planifiée.',
    sections: [
      {
        titre: 'À savoir',
        points: [
          'La date d’une tournée existante ne peut pas être changée : annulez-la et planifiez-en une autre.',
          'Une ressource tombée en panne doit être remplacée avant d’enregistrer.',
        ],
      },
    ],
  },
  {
    id: 'tournees',
    route: '/tournees',
    titre: 'Tournées',
    publics: ['RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE', 'ADMINISTRATEUR'],
    resume: 'Toutes les tournées, filtrables par statut et par période.',
    sections: [
      {
        titre: 'Lire une tournée',
        points: [
          'Statut (planifiée, en cours, terminée, annulée), chef d’équipe et avancement en % des récoltes collectées.',
          'Les récoltes à collecter et les ressources affectées.',
          '« Modifier » et « Annuler la tournée » ne sont possibles que pour une tournée planifiée.',
        ],
      },
    ],
  },
  {
    id: 'mes-tournees',
    route: '/tournees/mes-tournees',
    titre: 'Mes tournées',
    publics: ['CHEF_EQUIPE'],
    resume: 'Sur le terrain : suivez vos tournées et saisissez ce qui a été récolté.',
    sections: [
      {
        titre: 'Pendant la tournée',
        points: [
          'Démarrez la tournée en arrivant au premier verger.',
          'Pour chaque verger : saisissez la quantité récoltée (kg) et son état.',
          'Un problème (panne, accès impossible) ? « Signaler le problème » prévient le responsable.',
        ],
      },
      {
        titre: 'Clôturer',
        points: ['À la fin, clôturez la tournée : les quantités sont transmises aux agriculteurs, au pressoir et au tableau de bord.'],
      },
    ],
  },

  // ---------------------------------------------------------------- Logistique
  {
    id: 'ressources',
    route: '/ressources',
    titre: 'Ressources de la coopérative',
    publics: ['RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE', 'ADMINISTRATEUR'],
    resume: 'Ouvriers, tracteurs, bennes et matériel : leur état et leur calendrier.',
    sections: [
      {
        titre: 'Inventaire',
        points: [
          'Filtrez par type (ouvriers, tracteurs…) ou cherchez par nom.',
          '« Disponibilité le » : voyez qui est libre à une date donnée, et pourquoi une ressource ne l’est pas.',
          '« Tournées » : le calendrier des tournées d’une ressource.',
        ],
      },
      {
        titre: 'Changer l’état (responsable logistique)',
        points: [
          'En état de marche, En maintenance ou Hors service : touchez l’état voulu.',
          'Une ressource mise en panne alors qu’elle est prévue dans une tournée doit y être remplacée : le responsable de collecte est prévenu.',
        ],
      },
    ],
  },

  // ---------------------------------------------------------------- Pressoir
  {
    id: 'receptions',
    route: '/pressoir/receptions',
    titre: 'Réceptions au pressoir',
    publics: ['RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'],
    resume: 'Pesez chaque benne à son arrivée et suivez la capacité du pressoir.',
    sections: [
      {
        titre: 'Enregistrer une réception',
        points: [
          'Choisissez la tournée, puis la benne qui arrive.',
          'Saisissez le poids pesé (kg) et la qualité des olives : Extra, Courante ou Lampante.',
          'La réception est refusée si elle dépasse la capacité restante du jour.',
        ],
      },
      {
        titre: 'Capacité de traitement',
        points: ['Annoncez une capacité différente pour un jour (maintenance, panne, fermeture) : les responsables de collecte en tiennent compte pour planifier.'],
      },
    ],
  },

  // ---------------------------------------------------------------- Pilotage / administration
  {
    id: 'dashboard',
    route: '/dashboard',
    titre: 'Tableau de bord',
    publics: ['RESPONSABLE_COLLECTE', 'RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'],
    resume: 'Les chiffres clés du mois : récoltes, collecte et pressoirs.',
    sections: [
      {
        titre: 'Lire les indicateurs',
        points: [
          'Changez de mois avec les flèches à côté de la date.',
          'Les chiffres sont recalculés toutes les 30 minutes : « Calculé le … à … » indique leur fraîcheur.',
          'Rendement par verger, délai moyen de collecte (de la demande au départ de la tournée), remplissage des bennes (poids pesé / capacité).',
          'Sous chaque graphique, « Voir les valeurs » affiche les nombres exacts.',
        ],
      },
    ],
  },
  {
    id: 'admin-comptes',
    route: '/admin/comptes',
    titre: 'Comptes',
    publics: ['ADMINISTRATEUR'],
    resume: 'Valider les inscriptions et gérer les comptes du personnel.',
    sections: [
      {
        titre: 'Actions',
        points: [
          'Demandes en attente : validez ou refusez chaque inscription d’agriculteur.',
          '« Nouveau compte » : créez un compte du personnel ; un responsable pressoir doit être lié à un pressoir (un compte par pressoir).',
          'Modifier, désactiver/activer un compte, réinitialiser un mot de passe. Vous ne pouvez pas désactiver votre propre compte.',
        ],
      },
    ],
  },
  {
    id: 'admin-imports',
    route: '/admin/imports',
    titre: 'Imports de données',
    publics: ['ADMINISTRATEUR'],
    resume: 'Le suivi des données reçues des sources externes (météo, capteurs de maturité).',
    sections: [
      {
        titre: 'À savoir',
        points: [
          'Les imports sont automatiques et périodiques ; chaque ligne est contrôlée avant d’entrer en base.',
          'Un import affiche le nombre de lignes acceptées et rejetées, avec la raison des rejets.',
        ],
      },
    ],
  },
];

/** Public courant : le rôle de l'utilisateur connecté, sinon visiteur. */
export function publicDe(role: RoleUtilisateur | null): Public {
  return role ?? 'VISITEUR';
}

export function ficheVisible(fiche: FicheAide, pub: Public): boolean {
  return !fiche.publics || fiche.publics.includes(pub);
}

function correspond(route: string, chemin: string): boolean {
  const motif = route
    .split('/')
    .map((segment) => (segment.startsWith(':') ? '[^/]+' : segment))
    .join('/');
  return new RegExp(`^${motif}$`).test(chemin);
}

/**
 * Fiche de l'écran courant pour ce public (aide contextuelle). Une route fixe
 * (/vergers/nouveau) l'emporte sur une route à paramètre (/vergers/:id).
 */
export function ficheDeLaPage(url: string, pub: Public): FicheAide | null {
  const chemin = url.split(/[?#]/)[0] || '/';
  const candidates = FICHES_AIDE.filter((f) => ficheVisible(f, pub) && correspond(f.route, chemin));
  return candidates.find((f) => !f.route.includes(':')) ?? candidates[0] ?? null;
}

// --------------------------------------------------------------------------
// Visite guidée : quelques étapes par rôle. « cible » désigne un élément
// marqué data-visite="…" (liens du menu, cloche, bouton d'aide) ; sans cible,
// la bulle s'affiche au centre de l'écran.
// --------------------------------------------------------------------------
export interface EtapeVisite {
  titre: string;
  texte: string;
  cible?: string;
  /** L'élément est dans le menu latéral : sur téléphone, il faut l'ouvrir. */
  dansMenu?: boolean;
}

const lien = (route: string, titre: string, texte: string): EtapeVisite => ({
  cible: route,
  titre,
  texte,
  dansMenu: true,
});

const ETAPES_FIN: EtapeVisite[] = [
  {
    cible: 'notifications',
    titre: 'Vos notifications',
    texte: 'La cloche vous prévient de ce qui vous concerne : récolte validée, tournée planifiée, alerte… Le chiffre rouge compte les non lues.',
  },
  {
    cible: 'aide',
    titre: 'L’aide, à tout moment',
    texte: 'Ce bouton ouvre l’aide de l’écran où vous êtes. Vous pourrez aussi y relancer cette visite.',
  },
];

const ETAPES_PAR_ROLE: Record<RoleUtilisateur, EtapeVisite[]> = {
  AGRICULTEUR: [
    lien('/vergers', 'Mes vergers', 'Déclarez vos vergers et leurs parcelles, et suivez leur maturité.'),
    lien('/recoltes/declarer', 'Déclarer une récolte', 'Quand un verger est prêt, demandez à la coopérative de venir récolter.'),
    lien('/recoltes/mes-recoltes', 'Mes récoltes', 'Suivez chaque demande : validée, planifiée dans une tournée, terminée.'),
    lien('/alertes/signaler', 'Signaler un problème', 'Pluie, ravageurs, olives mûres : prévenez la coopérative, elle vous propose une solution.'),
  ],
  RESPONSABLE_COLLECTE: [
    lien('/recoltes/validation', 'File de collecte', 'Validez les récoltes déclarées par les agriculteurs.'),
    lien('/alertes', 'Alertes terrain', 'Les problèmes signalés, chacun avec une solution proposée.'),
    lien('/tournees/planifier', 'Planifier une tournée', 'Date, chef d’équipe, récoltes et ressources disponibles ce jour-là.'),
    lien('/dashboard', 'Tableau de bord', 'Rendements, délais de collecte et remplissage des bennes, mois par mois.'),
  ],
  CHEF_EQUIPE: [
    lien('/tournees/mes-tournees', 'Mes tournées', 'Vos tournées du jour : saisissez les quantités récoltées verger par verger, puis clôturez.'),
  ],
  RESPONSABLE_LOGISTIQUE: [
    lien('/ressources', 'Ressources', 'Ouvriers, tracteurs, bennes et matériel : mettez à jour leur état et consultez leur calendrier.'),
    lien('/tournees', 'Tournées', 'Les tournées planifiées, pour préparer le matériel.'),
  ],
  RESPONSABLE_PRESSOIR: [
    lien('/pressoir/receptions', 'Réceptions pressoir', 'Pesez chaque benne à son arrivée et annoncez la capacité de votre pressoir.'),
    lien('/dashboard', 'Tableau de bord', 'Olives reçues, qualité et capacité utilisée, mois par mois.'),
  ],
  ADMINISTRATEUR: [
    lien('/admin/comptes', 'Comptes', 'Validez les inscriptions des agriculteurs et gérez les comptes du personnel.'),
    lien('/admin/imports', 'Imports de données', 'Suivez les données météo et capteurs reçues automatiquement.'),
    lien('/dashboard', 'Tableau de bord', 'Les indicateurs de toute la coopérative.'),
  ],
};

export function etapesVisite(role: RoleUtilisateur, prenom: string): EtapeVisite[] {
  return [
    {
      titre: `Bienvenue sur OliveConnect${prenom ? ', ' + prenom : ''} !`,
      texte: 'En une minute, voici où trouver ce dont vous avez besoin. Vous pouvez quitter la visite à tout moment.',
    },
    ...ETAPES_PAR_ROLE[role],
    ...ETAPES_FIN,
  ];
}
