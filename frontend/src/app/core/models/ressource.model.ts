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

/** Calendrier d'une ressource : une entrée par tournée où elle est affectée. */
export interface CalendrierRessourceEntry {
  tourneeId: string;
  dateTournee: string;
  statutTournee: StatutTournee;
  creneauDebut?: string;
  creneauFin?: string;
}
