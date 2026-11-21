import { StatutRessource, TypeRessource } from './enums';

export interface CreneauDisponibilite {
  id?: string;
  debut: string;
  fin: string;
  statut: string;
  tourneeId?: string;
}

export interface Ressource {
  id: string;
  type: TypeRessource;
  libelle: string;
  statut: StatutRessource;
  responsableLogistiqueId?: string;
  attributsSpecifiques?: Record<string, unknown>;
  disponibilites: CreneauDisponibilite[];
}

export interface CreateRessourceRequest {
  type: TypeRessource;
  libelle: string;
  responsableLogistiqueId?: string;
  attributsSpecifiques?: Record<string, unknown>;
}
