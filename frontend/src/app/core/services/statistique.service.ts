import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { StatistiqueAgregee } from '../models/statistique.model';

@Injectable({ providedIn: 'root' })
export class StatistiqueService {
  private readonly baseUrl = `${environment.apiUrl}/statistiques`;

  constructor(private readonly http: HttpClient) {}

  tableauDeBord(periode?: string): Observable<StatistiqueAgregee[]> {
    return this.http.get<StatistiqueAgregee[]>(this.baseUrl, {
      params: periode ? { periode } : {},
    });
  }
}
