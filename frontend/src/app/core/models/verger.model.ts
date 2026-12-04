import { StatutVerger } from './enums';
import { GeoPoint } from './geo.model';

export interface Parcelle {
  id?: string;
  nom: string;
  superficie: number;
  nombreArbres: number;
  niveauMaturite: number;
  varieteId?: string;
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
  parcelles: Parcelle[];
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
