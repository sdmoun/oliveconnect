import { StatutAlerte, StatutRecolte, TypeAlerte, TypeRecolte } from './enums';
import { GeoPoint } from './geo.model';

export interface AlerteVerger {
  id: string;
  vergerId: string;
  vergerNom?: string;
  agriculteurId: string;
  type: TypeAlerte;
  description: string;
  geolocalisation: GeoPoint;
  statut: StatutAlerte;
  dateSignalement: string;
  traitePar?: string;
  dateTraitement?: string;
}

/** Récolte du verger concerné, avec la tournée où elle est planifiée le cas échéant. */
export interface RecolteProposee {
  id: string;
  statut: StatutRecolte;
  type: TypeRecolte;
  dateSouhaitee: string;
  quantiteEstimee: number;
  tourneeId?: string;
  dateTournee?: string;
}

/** Solution proposée au responsable pour une alerte ouverte, selon son type (GET /api/alertes/solutions). */
export interface AlerteSolution {
  alerteId: string;
  type: TypeAlerte;
  titre: string;
  recommandation: string;
  agriculteurNom?: string;
  agriculteurTelephone?: string;
  recoltes: RecolteProposee[];
  /** Aucune demande de récolte alors qu'il en faudrait une : proposer d'inviter l'agriculteur. */
  inviterDeclaration: boolean;
}

export interface CreateAlerteRequest {
  vergerId: string;
  type: TypeAlerte;
  description: string;
  geolocalisation: GeoPoint;
}
