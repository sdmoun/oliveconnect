import { StatutRessource, StatutTournee, StatutVerger, TypeRessource } from './enums';
import { GeoPoint } from './geo.model';

export interface AffectationRessource {
  ressourceId: string;
  type: TypeRessource;
  creneauDebut: string;
  creneauFin: string;
}

export interface Tournee {
  id: string;
  dateTournee: string;
  responsableCollecteId: string;
  chefEquipeId: string;
  statut: StatutTournee;
  recolteIds: string[];
  ressourcesAffectees: AffectationRessource[];
  avancement: number;
  quantiteTotaleRecoltee: number;
  dateDebut?: string;
  dateFin?: string;
}

export interface AffectationRequest {
  ressourceId: string;
  creneauDebut: string;
  creneauFin: string;
}

export interface PlanifierTourneeRequest {
  dateTournee: string;
  chefEquipeId: string;
  recolteIds: string[];
  ressources?: AffectationRequest[];
}

/** Nouvelle composition d'une tournée PLANIFIEE (la date n'est pas modifiable). */
export interface ModifierTourneeRequest {
  chefEquipeId: string;
  recolteIds: string[];
  ressources: AffectationRequest[];
}

export interface QuantiteRecolteeRequest {
  recolteId: string;
  quantiteRecoltee: number;
}

/** avancement : fraction 0 à 1 (le formulaire le saisit en %, converti avant l'envoi). */
export interface AvancementRequest {
  avancement: number;
  quantites?: QuantiteRecolteeRequest[];
}

export interface TerminerTourneeRequest {
  quantites: QuantiteRecolteeRequest[];
}

/** Récolte d'une tournée, déjà enrichie côté serveur (verger + agriculteur résolus). */
export interface RecolteDetail {
  id: string;
  vergerId: string | null;
  vergerNom: string;
  vergerLocalisation: GeoPoint | null;
  /** Statut actuel du verger (le chef d'équipe le fait évoluer pendant la tournée). */
  vergerStatut: StatutVerger | null;
  agriculteurNom: string;
  quantiteEstimee: number;
  /** Quantité déjà constatée (saisie progressive), null tant que rien n'est saisi. */
  quantiteRecoltee: number | null;
}

/** Ressource affectée à une tournée, déjà enrichie côté serveur (libellé résolu). */
export interface RessourceDetail {
  ressourceId: string;
  type: TypeRessource;
  libelle: string;
  /** État physique actuel : autre que DISPONIBLE = en panne (à remplacer si la tournée est planifiée). */
  statut: StatutRessource | null;
}

/** Vue enrichie d'une tournée pour l'écran « Tournées » : un seul appel, pas de GET séparé par ressource annexe. */
export interface TourneeDetail {
  id: string;
  dateTournee: string;
  chefEquipeId: string;
  chefEquipeNom: string;
  statut: StatutTournee;
  recoltes: RecolteDetail[];
  ressources: RessourceDetail[];
  avancement: number;
  quantiteTotaleRecoltee: number;
  dateDebut?: string;
  dateFin?: string;
}

/**
 * Vue minimale d'une tournée recevable au pressoir (EN_COURS ou TERMINEE) : alimente la
 * liste déroulante « Tournée » de l'écran Réceptions au pressoir (RESPONSABLE_PRESSOIR n'a
 * pas accès à TourneeDetail, voir GET /api/tournees/recevables côté backend).
 */
/** Tournée recevable au pressoir : ses bennes et le poids attendu (récolté si saisi, sinon estimé). */
export interface TourneeRecevable {
  id: string;
  dateTournee: string;
  chefEquipeNom: string;
  statut: StatutTournee;
  bennes: { id: string; libelle: string }[];
  poidsAttendu: number;
}
