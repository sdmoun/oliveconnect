import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { TypeRessource } from '../models/enums';
import {
  CalendrierRessourceEntry,
  CreateRessourceRequest,
  Ressource,
  RessourceBenne,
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

  /** Liste déroulante « Benne » de l'écran Réceptions au pressoir — statut DISPONIBLE filtré côté serveur. */
  bennesDisponibles(): Observable<RessourceBenne[]> {
    return this.http.get<RessourceBenne[]>(`${this.baseUrl}/bennes-disponibles`);
  }

  create(request: CreateRessourceRequest): Observable<Ressource> {
    return this.http.post<Ressource>(this.baseUrl, request);
  }

  calendrier(id: string): Observable<CalendrierRessourceEntry[]> {
    return this.http.get<CalendrierRessourceEntry[]>(`${this.baseUrl}/${id}/calendrier`);
  }
}
