/** Indicateurs d'un mois (toute l'exploitation, ou le pressoir du responsable connecté). */
export interface IndicateursMois {
  quantiteRecoltee: number | null;
  quantiteEstimee: number | null;
  nbRecoltes: number | null;
  nbTourneesTerminees: number | null;
  delaiMoyenCollecteHeures: number | null;
  poidsRecu: number | null;
  nbBennes: number | null;
  tauxRemplissageBennes: number | null;
  tauxUtilisationCapacite: number | null;
  repartitionQualite: Record<string, number>;
}

export interface PointTendance {
  periode: string;
  quantiteRecoltee: number;
  poidsRecu: number;
}

export interface PressoirStat {
  pressoirId: string;
  nom: string;
  poidsRecu: number;
  nbBennes: number;
  capaciteCumulee: number;
  tauxUtilisationCapacite: number | null;
  tauxRemplissageBennes: number | null;
  repartitionQualite: Record<string, number>;
}

export interface VergerStat {
  vergerId: string;
  nom: string;
  quantiteRecoltee: number;
  quantiteEstimee: number;
  rendementMoyen: number | null;
  delaiMoyenCollecteHeures: number | null;
}

/** GET /api/statistiques?periode=aaaa-mm — vue GLOBALE, ou PRESSOIR pour le responsable du pressoir. */
export interface TableauDeBord {
  periode: string;
  vue: 'GLOBALE' | 'PRESSOIR';
  calculeLe: string | null;
  indicateurs: IndicateursMois | null;
  precedent: IndicateursMois | null;
  tendance: PointTendance[];
  pressoirs: PressoirStat[];
  vergers: VergerStat[];
}
