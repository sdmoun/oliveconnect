import { StatutRessource, StatutTournee, TypeRessource } from './enums';

export interface Ressource {
  id: string;
  type: TypeRessource;
  libelle: string;
  statut: StatutRessource;
  responsableLogistiqueId?: string;
  attributsSpecifiques?: Record<string, unknown>;
}

export interface CreateRessourceRequest {
  type: TypeRessource;
  libelle: string;
  responsableLogistiqueId?: string;
  attributsSpecifiques?: Record<string, unknown>;
}

/**
 * Vue minimale d'une benne disponible : alimente la liste déroulante « Benne » de l'écran
 * Réceptions au pressoir (RESPONSABLE_PRESSOIR n'a pas accès à Ressource, voir
 * GET /api/ressources/bennes-disponibles côté backend).
 */
export interface RessourceBenne {
  id: string;
  libelle: string;
}

/**
 * Disponibilité d'une ressource à une date précise (GET /api/ressources/disponibilite) :
 * motif renseigné seulement si elle est indisponible ce jour-là.
 */
export interface DisponibiliteRessource {
  id: string;
  type: TypeRessource;
  libelle: string;
  statut: StatutRessource;
  disponible: boolean;
  motif?: string;
  tourneeId?: string;
  attributsSpecifiques?: Record<string, unknown>;
}

export interface UpdateRessourceRequest {
  libelle: string;
  attributsSpecifiques?: Record<string, unknown>;
}

/** Réponse d'un changement de statut : tournées à venir qui comptent encore sur la ressource. */
export interface ChangementStatutRessource {
  ressource: Ressource;
  tourneesImpactees: { id: string; dateTournee: string; statut: StatutTournee }[];
}

/** Calendrier d'une ressource : une entrée par tournée où elle est affectée. */
export interface CalendrierRessourceEntry {
  tourneeId: string;
  dateTournee: string;
  statutTournee: StatutTournee;
  creneauDebut?: string;
  creneauFin?: string;
}
