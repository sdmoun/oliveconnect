import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { TableauDeBord } from '../models/statistique.model';

@Injectable({ providedIn: 'root' })
export class StatistiqueService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/statistiques`;

  tableauDeBord(periode?: string): Observable<TableauDeBord> {
    return this.http.get<TableauDeBord>(this.baseUrl, { params: periode ? { periode } : {} });
  }

  /** Administrateur : recalcul immédiat d'un mois, sans attendre le job planifié. */
  recalculer(periode: string): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/recalculer`, null, { params: { periode } });
  }
}
