import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { StatutRecolte } from '../models/enums';
import { CreateRecolteRequest, Recolte, RecolteDetaillee } from '../models/recolte.model';

@Injectable({ providedIn: 'root' })
export class RecolteService {
  private readonly baseUrl = `${environment.apiUrl}/recoltes`;

  constructor(private readonly http: HttpClient) {}

  declarer(request: CreateRecolteRequest): Observable<Recolte> {
    return this.http.post<Recolte>(this.baseUrl, request);
  }

  mesRecoltes(): Observable<Recolte[]> {
    return this.http.get<Recolte[]>(`${this.baseUrl}/mes-recoltes`);
  }

  /** Vue enrichie (verger + agriculteur résolus) : file de validation, planifier une tournée. */
  findAll(statut?: StatutRecolte): Observable<RecolteDetaillee[]> {
    return this.http.get<RecolteDetaillee[]>(this.baseUrl, { params: statut ? { statut } : {} });
  }

  annuler(id: string): Observable<Recolte> {
    return this.http.patch<Recolte>(`${this.baseUrl}/${id}/annuler`, {});
  }

  valider(id: string): Observable<Recolte> {
    return this.http.patch<Recolte>(`${this.baseUrl}/${id}/valider`, {});
  }
}
