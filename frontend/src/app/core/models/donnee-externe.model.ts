import { StatutVerger } from './enums';

export interface DonneeMeteo {
  id: string;
  vergerId: string;
  date: string;
  temperature: number;
  pluviometrieMm: number;
  humidite: number;
}

export interface DonneeCapteurMaturite {
  id: string;
  vergerId: string;
  date: string;
  niveauMaturiteMesure: number;
  capteurId: string;
}

/** Panneau « Détail du verger » : dernière météo + historique récent (maturité, météo). */
export interface DetailVerger {
  vergerId: string;
  vergerNom: string;
  statut: StatutVerger;
  niveauMaturite: number;
  derniereMeteo?: DonneeMeteo;
  dixDerniersMaturite: DonneeCapteurMaturite[];
  dixDerniersMeteo: DonneeMeteo[];
}
