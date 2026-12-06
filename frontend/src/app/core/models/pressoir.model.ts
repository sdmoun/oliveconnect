import { QualiteOlive } from './enums';
import { GeoPoint } from './geo.model';

export interface Pressoir {
  id: string;
  nom: string;
  localisation: GeoPoint;
  /** Kilogrammes que le pressoir peut recevoir par jour. */
  capaciteJournaliere: number;
  responsablePressoirId?: string;
  /** Jour de la charge ci-dessous (aaaa-mm-jj, aujourd'hui par défaut). */
  jour: string;
  poidsRecuDuJour: number;
  capaciteRestanteDuJour: number;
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
