export type RoleUtilisateur =
  | 'AGRICULTEUR'
  | 'RESPONSABLE_COLLECTE'
  | 'CHEF_EQUIPE'
  | 'RESPONSABLE_LOGISTIQUE'
  | 'RESPONSABLE_PRESSOIR'
  | 'ADMINISTRATEUR';

export type StatutVerger =
  | 'EN_ATTENTE'
  | 'MATURITE_OPTIMALE'
  | 'EN_COURS_RECOLTE'
  | 'RECOLTE'
  | 'PROBLEME_SIGNALE';

export type TypeAlerte = 'MATURITE_OPTIMALE' | 'PLUIE' | 'RAVAGEUR' | 'AUTRE';

export type StatutAlerte = 'NOUVELLE' | 'EN_COURS_TRAITEMENT' | 'TRAITEE' | 'IGNOREE';

export type TypeRecolte = 'PLANIFIEE' | 'URGENTE';

export type StatutRecolte =
  | 'DEMANDEE'
  | 'VALIDEE'
  | 'PLANIFIEE'
  | 'EN_COURS'
  | 'TERMINEE'
  | 'ANNULEE';

export type StatutTournee = 'PLANIFIEE' | 'EN_COURS' | 'TERMINEE' | 'ANNULEE';

export type TypeRessource = 'OUVRIER' | 'TRACTEUR' | 'BENNE' | 'MATERIEL';

export type StatutRessource = 'DISPONIBLE' | 'MAINTENANCE' | 'INDISPONIBLE';

export type QualiteOlive = 'EXTRA' | 'COURANTE' | 'LAMPANTE';

export const LABELS_QUALITE_OLIVE: Record<QualiteOlive, string> = {
  EXTRA: 'Extra',
  COURANTE: 'Courante',
  LAMPANTE: 'Lampante',
};

export type StatutCompte = 'EN_ATTENTE' | 'VALIDE' | 'REFUSE';

export const LABELS_STATUT_COMPTE: Record<StatutCompte, string> = {
  EN_ATTENTE: 'En attente de validation',
  VALIDE: 'Validé',
  REFUSE: 'Refusé',
};

export const LABELS_STATUT_VERGER: Record<StatutVerger, string> = {
  EN_ATTENTE: 'En attente',
  MATURITE_OPTIMALE: 'Maturité optimale',
  EN_COURS_RECOLTE: 'En cours de récolte',
  RECOLTE: 'Récolté',
  PROBLEME_SIGNALE: 'Problème signalé',
};

export const LABELS_STATUT_ALERTE: Record<StatutAlerte, string> = {
  NOUVELLE: 'Nouvelle',
  EN_COURS_TRAITEMENT: 'En cours de traitement',
  TRAITEE: 'Traitée',
  IGNOREE: 'Ignorée',
};

export const LABELS_TYPE_ALERTE: Record<TypeAlerte, string> = {
  MATURITE_OPTIMALE: 'Maturité optimale',
  PLUIE: 'Pluie',
  RAVAGEUR: 'Ravageur',
  AUTRE: 'Autre',
};

export const LABELS_TYPE_RECOLTE: Record<TypeRecolte, string> = {
  PLANIFIEE: 'Planifiée',
  URGENTE: 'Urgente',
};

/** Phrase expliquant à l'agriculteur où en est sa récolte (écran « Mes récoltes »). */
export const DESCRIPTIONS_STATUT_RECOLTE: Record<StatutRecolte, string> = {
  DEMANDEE: 'En attente de validation par la coopérative.',
  VALIDEE: 'Validée par la coopérative, en attente de planification dans une tournée.',
  PLANIFIEE: 'Planifiée dans une tournée : une équipe viendra récolter à la date prévue.',
  EN_COURS: 'La récolte est en cours sur le terrain.',
  TERMINEE: 'Récolte terminée.',
  ANNULEE: 'Récolte annulée : elle ne sera pas planifiée.',
};

export const LABELS_STATUT_RECOLTE: Record<StatutRecolte, string> = {
  DEMANDEE: 'Demandée',
  VALIDEE: 'Validée',
  PLANIFIEE: 'Planifiée',
  EN_COURS: 'En cours',
  TERMINEE: 'Terminée',
  ANNULEE: 'Annulée',
};

export const LABELS_TYPE_RESSOURCE: Record<TypeRessource, string> = {
  BENNE: 'Benne',
  TRACTEUR: 'Tracteur',
  OUVRIER: 'Ouvrier',
  MATERIEL: 'Matériel',
};

/** État physique de la ressource (indépendant de la date ; la disponibilité à une date se calcule). */
export const LABELS_STATUT_RESSOURCE: Record<StatutRessource, string> = {
  DISPONIBLE: 'En état de marche',
  MAINTENANCE: 'En maintenance',
  INDISPONIBLE: 'Hors service',
};

export const LABELS_STATUT_TOURNEE: Record<StatutTournee, string> = {
  PLANIFIEE: 'Planifiée',
  EN_COURS: 'En cours',
  TERMINEE: 'Terminée',
  ANNULEE: 'Annulée',
};

export const LABELS_ROLE_UTILISATEUR: Record<RoleUtilisateur, string> = {
  AGRICULTEUR: 'Agriculteur',
  RESPONSABLE_COLLECTE: 'Responsable collecte',
  CHEF_EQUIPE: "Chef d'équipe",
  RESPONSABLE_LOGISTIQUE: 'Responsable logistique',
  RESPONSABLE_PRESSOIR: 'Responsable pressoir',
  ADMINISTRATEUR: 'Administrateur',
};
