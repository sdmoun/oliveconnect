import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { StatutRessource, TypeRessource } from '../models/enums';
import {
  CalendrierRessourceEntry,
  ChangementStatutRessource,
  CreateRessourceRequest,
  DisponibiliteRessource,
  Ressource,
  RessourceBenne,
  UpdateRessourceRequest,
} from '../models/ressource.model';

@Injectable({ providedIn: 'root' })
export class RessourceService {
  private readonly baseUrl = `${environment.apiUrl}/ressources`;

  constructor(private readonly http: HttpClient) {}

  findAll(filtres?: { type?: TypeRessource }): Observable<Ressource[]> {
    const params: Record<string, string> = {};
    if (filtres?.type) params['type'] = filtres.type;
    return this.http.get<Ressource[]>(this.baseUrl, { params });
  }

  /** Ressources disponibles pour une date (YYYY-MM-DD) : statut DISPONIBLE et non mobilisées ce jour-là. */
  disponibles(filtres: { type?: TypeRessource; date: string }): Observable<Ressource[]> {
    const params: Record<string, string> = { date: filtres.date };
    if (filtres.type) params['type'] = filtres.type;
    return this.http.get<Ressource[]>(`${this.baseUrl}/disponibles`, { params });
  }

  /**
   * Toutes les ressources et leur disponibilité au jour donné (YYYY-MM-DD), avec le motif
   * si elles sont prises. tourneeExclue : tournée en cours de modification.
   */
  disponibilite(date: string, tourneeExclue?: string): Observable<DisponibiliteRessource[]> {
    const params: Record<string, string> = { date };
    if (tourneeExclue) params['tourneeExclue'] = tourneeExclue;
    return this.http.get<DisponibiliteRessource[]>(`${this.baseUrl}/disponibilite`, { params });
  }

  /** Liste déroulante « Benne » de l'écran Réceptions au pressoir — statut DISPONIBLE filtré côté serveur. */
  bennesDisponibles(): Observable<RessourceBenne[]> {
    return this.http.get<RessourceBenne[]>(`${this.baseUrl}/bennes-disponibles`);
  }

  create(request: CreateRessourceRequest): Observable<Ressource> {
    return this.http.post<Ressource>(this.baseUrl, request);
  }

  modifier(id: string, request: UpdateRessourceRequest): Observable<Ressource> {
    return this.http.put<Ressource>(`${this.baseUrl}/${id}`, request);
  }

  changerStatut(id: string, statut: StatutRessource): Observable<ChangementStatutRessource> {
    return this.http.patch<ChangementStatutRessource>(`${this.baseUrl}/${id}/statut`, null, { params: { statut } });
  }

  calendrier(id: string): Observable<CalendrierRessourceEntry[]> {
    return this.http.get<CalendrierRessourceEntry[]>(`${this.baseUrl}/${id}/calendrier`);
  }
}
