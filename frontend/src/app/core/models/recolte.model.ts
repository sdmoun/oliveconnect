import { StatutRecolte, TypeRecolte } from './enums';

export interface Recolte {
  id: string;
  vergerId: string;
  agriculteurId: string;
  type: TypeRecolte;
  statut: StatutRecolte;
  dateSouhaitee: string;
  quantiteEstimee: number;
  quantiteRecoltee?: number;
  tourneeId?: string;
  commentaire?: string;
  dateCreation?: string;
  dateModification?: string;
}

/** Vue enrichie d'une récolte (verger + agriculteur déjà résolus côté serveur) — file de validation, planifier une tournée. */
export interface RecolteDetaillee {
  id: string;
  vergerNom: string;
  agriculteurNom: string;
  type: TypeRecolte;
  statut: StatutRecolte;
  dateSouhaitee: string;
  quantiteEstimee: number;
  quantiteRecoltee?: number;
  tourneeId?: string;
  commentaire?: string;
  dateCreation?: string;
  dateModification?: string;
  /** Pluie mesurée sur le verger dans les dernières 24h (avertissement « Planifier tournée »). */
  pluieRecente24h: boolean;
}

export interface CreateRecolteRequest {
  vergerId: string;
  type: TypeRecolte;
  dateSouhaitee: string;
  quantiteEstimee: number;
  commentaire?: string;
}
