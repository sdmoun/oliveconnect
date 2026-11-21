export interface StatistiqueAgregee {
  id: string;
  vergerId: string;
  periode: string;
  rendementMoyen?: number;
  delaiMoyenCollecteHeures?: number;
  tauxRemplissageBennes?: number;
  calculeLe?: string;
}
