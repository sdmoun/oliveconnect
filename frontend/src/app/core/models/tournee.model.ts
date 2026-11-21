import { StatutTournee, TypeRessource } from './enums';

export interface AffectationRessource {
  ressourceId: string;
  type: TypeRessource;
  creneauDebut: string;
  creneauFin: string;
}

export interface Tournee {
  id: string;
  dateTournee: string;
  responsableCollecteId: string;
  chefEquipeId: string;
  statut: StatutTournee;
  recolteIds: string[];
  ressourcesAffectees: AffectationRessource[];
  avancement: number;
  quantiteTotaleRecoltee: number;
  dateDebut?: string;
  dateFin?: string;
}

export interface AffectationRequest {
  ressourceId: string;
  creneauDebut: string;
  creneauFin: string;
}

export interface PlanifierTourneeRequest {
  dateTournee: string;
  chefEquipeId: string;
  recolteIds: string[];
  ressources?: AffectationRequest[];
}

export interface AvancementRequest {
  avancement: number;
  quantiteTotaleRecoltee: number;
}
