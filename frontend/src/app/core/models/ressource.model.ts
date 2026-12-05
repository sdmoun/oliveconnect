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

/** Calendrier d'une ressource : une entrée par tournée où elle est affectée. */
export interface CalendrierRessourceEntry {
  tourneeId: string;
  dateTournee: string;
  statutTournee: StatutTournee;
  creneauDebut?: string;
  creneauFin?: string;
}
