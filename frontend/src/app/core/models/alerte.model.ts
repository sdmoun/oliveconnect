import { StatutAlerte, TypeAlerte } from './enums';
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

export interface CreateAlerteRequest {
  vergerId: string;
  type: TypeAlerte;
  description: string;
  geolocalisation: GeoPoint;
}
