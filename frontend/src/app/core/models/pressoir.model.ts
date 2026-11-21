import { QualiteOlive } from './enums';
import { GeoPoint } from './geo.model';

export interface Pressoir {
  id: string;
  nom: string;
  localisation: GeoPoint;
  capaciteTotale: number;
  capaciteDisponible: number;
  responsablePressoirId?: string;
}

export interface ReceptionPressoir {
  id: string;
  tourneeId: string;
  pressoirId: string;
  benneRessourceId: string;
  poids: number;
  qualite: QualiteOlive;
  dateReception: string;
  responsablePressoirId?: string;
}

export interface CreateReceptionRequest {
  tourneeId: string;
  benneRessourceId: string;
  poids: number;
  qualite: QualiteOlive;
}
