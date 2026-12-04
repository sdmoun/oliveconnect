/** Résultat du dernier import d'un fichier (écran admin « Imports »). */
export interface JournalImport {
  fichier: string;
  date: string;
  crees: number;
  misAJour: number;
  ignores: number;
  rejets: string[];
}
