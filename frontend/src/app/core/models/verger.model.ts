import { StatutVerger } from './enums';
import { GeoPoint } from './geo.model';

/** Parcelle envoyée à la création d'un verger. */
export interface Parcelle {
  nom: string;
  superficie: number;
  nombreArbres: number;
  niveauMaturite: number;
  varieteId?: string;
}

/** Parcelle lue via GET /vergers/{id}/parcelles (collection séparée, référencée par vergerId). */
export interface ParcelleVerger {
  id: string;
  vergerId: string;
  nom: string;
  superficie: number;
  nombreArbres: number;
  niveauMaturite: number;
  varieteId?: string;
  varieteNom?: string;
}

export interface Verger {
  id: string;
  nom: string;
  agriculteurId: string;
  localisation: GeoPoint;
  superficie: number;
  statut: StatutVerger;
  niveauMaturite: number;
  /** Date du relevé capteur le plus récent (donnée dynamique, pas un champ du verger) ; absente si aucun relevé. */
  dateDerniereMesureMaturite?: string;
  /** Les parcelles elles-mêmes ne sont plus renvoyées avec le verger (voir ParcelleVerger). */
  nombreParcelles: number;
  dateCreation?: string;
}

/** Carte publique (visiteur, sans authentification) : aucune donnée personnelle. */
export interface VergerCartePublique {
  id: string;
  nom: string;
  localisation: GeoPoint;
  statut: StatutVerger;
  niveauMaturite: number;
  dateDerniereMesureMaturite?: string;
  varietes: string[];
}

export interface CreateVergerRequest {
  nom: string;
  agriculteurId?: string;
  localisation: GeoPoint;
  superficie: number;
  parcelles: Parcelle[];
}

export interface VarieteOlive {
  id: string;
  nom: string;
  typeHuile: string;
  periodeMaturiteTypique: string;
}
