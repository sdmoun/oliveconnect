import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CapaciteJour, CreateReceptionRequest, Pressoir, ReceptionPressoir } from '../models/pressoir.model';

@Injectable({ providedIn: 'root' })
export class PressoirService {
  private readonly baseUrl = `${environment.apiUrl}/pressoirs`;

  constructor(private readonly http: HttpClient) {}

  /** Pressoirs et leur charge du jour demandé (aaaa-mm-jj) ; aujourd'hui si omis. */
  findAll(jour?: string): Observable<Pressoir[]> {
    return this.http.get<Pressoir[]>(this.baseUrl, { params: jour ? { jour } : {} });
  }

  /** Planning de capacité sur {@code jours} jours à partir de {@code du} (aujourd'hui par défaut). */
  capacites(id: string, du?: string, jours = 7): Observable<CapaciteJour[]> {
    const params: Record<string, string> = { jours: String(jours) };
    if (du) params['du'] = du;
    return this.http.get<CapaciteJour[]>(`${this.baseUrl}/${id}/capacites`, { params });
  }

  /** Le responsable du pressoir communique sa capacité pour un jour (0 = fermé). */
  annoncerCapacite(id: string, jour: string, capacite: number, motif?: string): Observable<CapaciteJour> {
    return this.http.put<CapaciteJour>(`${this.baseUrl}/${id}/capacites/${jour}`, { capacite, motif });
  }

  retablirCapacite(id: string, jour: string): Observable<CapaciteJour> {
    return this.http.delete<CapaciteJour>(`${this.baseUrl}/${id}/capacites/${jour}`);
  }

  findById(id: string, jour?: string): Observable<Pressoir> {
    return this.http.get<Pressoir>(`${this.baseUrl}/${id}`, { params: jour ? { jour } : {} });
  }

  receptionsDuPressoir(pressoirId: string): Observable<ReceptionPressoir[]> {
    return this.http.get<ReceptionPressoir[]>(`${this.baseUrl}/${pressoirId}/receptions`);
  }

  enregistrerReception(pressoirId: string, request: CreateReceptionRequest): Observable<ReceptionPressoir> {
    return this.http.post<ReceptionPressoir>(`${this.baseUrl}/${pressoirId}/receptions`, request);
  }
}
