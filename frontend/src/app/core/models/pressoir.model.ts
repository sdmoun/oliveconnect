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
  /** Capacité qui s'applique ce jour-là : annoncée par le pressoir, sinon la capacité habituelle. */
  capaciteDuJour: number;
  motifCapaciteDuJour: string | null;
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

/** Une journée du planning de capacité d'un pressoir. */
export interface CapaciteJour {
  jour: string;
  capacite: number;
  /** true : capacité annoncée par le responsable du pressoir pour ce jour. */
  annoncee: boolean;
  motif: string | null;
  poidsRecu: number;
  capaciteRestante: number;
}
