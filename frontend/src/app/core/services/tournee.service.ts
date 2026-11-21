import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AvancementRequest, PlanifierTourneeRequest, Tournee } from '../models/tournee.model';

@Injectable({ providedIn: 'root' })
export class TourneeService {
  private readonly baseUrl = `${environment.apiUrl}/tournees`;

  constructor(private readonly http: HttpClient) {}

  planifier(request: PlanifierTourneeRequest): Observable<Tournee> {
    return this.http.post<Tournee>(this.baseUrl, request);
  }

  findAll(): Observable<Tournee[]> {
    return this.http.get<Tournee[]>(this.baseUrl);
  }

  mesTournees(): Observable<Tournee[]> {
    return this.http.get<Tournee[]>(`${this.baseUrl}/mes-tournees`);
  }

  demarrer(id: string): Observable<Tournee> {
    return this.http.patch<Tournee>(`${this.baseUrl}/${id}/demarrer`, {});
  }

  mettreAJourAvancement(id: string, request: AvancementRequest): Observable<Tournee> {
    return this.http.patch<Tournee>(`${this.baseUrl}/${id}/avancement`, request);
  }

  terminer(id: string): Observable<Tournee> {
    return this.http.patch<Tournee>(`${this.baseUrl}/${id}/terminer`, {});
  }
}
