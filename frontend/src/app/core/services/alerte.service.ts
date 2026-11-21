import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AlerteVerger, CreateAlerteRequest } from '../models/alerte.model';
import { StatutAlerte } from '../models/enums';

@Injectable({ providedIn: 'root' })
export class AlerteService {
  private readonly baseUrl = `${environment.apiUrl}/alertes`;

  constructor(private readonly http: HttpClient) {}

  signaler(request: CreateAlerteRequest): Observable<AlerteVerger> {
    return this.http.post<AlerteVerger>(this.baseUrl, request);
  }

  findAll(statut?: StatutAlerte): Observable<AlerteVerger[]> {
    return this.http.get<AlerteVerger[]>(this.baseUrl, {
      params: statut ? { statut } : {},
    });
  }

  mesSignalements(): Observable<AlerteVerger[]> {
    return this.http.get<AlerteVerger[]>(`${this.baseUrl}/mes-signalements`);
  }

  traiter(id: string, statut: StatutAlerte): Observable<AlerteVerger> {
    return this.http.patch<AlerteVerger>(`${this.baseUrl}/${id}/traiter`, { statut });
  }
}
