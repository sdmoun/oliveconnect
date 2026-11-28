import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { TypeRessource } from '../models/enums';
import { CalendrierRessourceEntry, CreateRessourceRequest, Ressource } from '../models/ressource.model';

@Injectable({ providedIn: 'root' })
export class RessourceService {
  private readonly baseUrl = `${environment.apiUrl}/ressources`;

  constructor(private readonly http: HttpClient) {}

  findAll(filtres?: { type?: TypeRessource; disponiblesSeulement?: boolean }): Observable<Ressource[]> {
    const params: Record<string, string> = {};
    if (filtres?.type) params['type'] = filtres.type;
    if (filtres?.disponiblesSeulement) params['disponiblesSeulement'] = 'true';
    return this.http.get<Ressource[]>(this.baseUrl, { params });
  }

  create(request: CreateRessourceRequest): Observable<Ressource> {
    return this.http.post<Ressource>(this.baseUrl, request);
  }

  calendrier(id: string): Observable<CalendrierRessourceEntry[]> {
    return this.http.get<CalendrierRessourceEntry[]>(`${this.baseUrl}/${id}/calendrier`);
  }
}
