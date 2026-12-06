import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { StatutVerger } from '../models/enums';
import {
  CreateVergerRequest,
  ParcelleVerger,
  Verger,
  VarieteOlive,
  VergerCartePublique,
} from '../models/verger.model';

@Injectable({ providedIn: 'root' })
export class VergerService {
  private readonly baseUrl = `${environment.apiUrl}/vergers`;

  constructor(private readonly http: HttpClient) {}

  findAll(filtres?: { agriculteurId?: string; statut?: StatutVerger }): Observable<Verger[]> {
    const params: Record<string, string> = {};
    if (filtres?.agriculteurId) params['agriculteurId'] = filtres.agriculteurId;
    if (filtres?.statut) params['statut'] = filtres.statut;
    return this.http.get<Verger[]>(this.baseUrl, { params });
  }

  cartePublique(): Observable<VergerCartePublique[]> {
    return this.http.get<VergerCartePublique[]>(`${this.baseUrl}/public/carte`);
  }

  findById(id: string): Observable<Verger> {
    return this.http.get<Verger>(`${this.baseUrl}/${id}`);
  }

  parcelles(vergerId: string): Observable<ParcelleVerger[]> {
    return this.http.get<ParcelleVerger[]>(`${this.baseUrl}/${vergerId}/parcelles`);
  }

  create(request: CreateVergerRequest): Observable<Verger> {
    return this.http.post<Verger>(this.baseUrl, request);
  }

  updateMaturite(id: string, niveauMaturite: number): Observable<Verger> {
    return this.http.patch<Verger>(`${this.baseUrl}/${id}/maturite`, null, {
      params: { niveauMaturite },
    });
  }
}

@Injectable({ providedIn: 'root' })
export class VarieteOliveService {
  private readonly baseUrl = `${environment.apiUrl}/varietes-olive`;

  constructor(private readonly http: HttpClient) {}

  findAll(): Observable<VarieteOlive[]> {
    return this.http.get<VarieteOlive[]>(this.baseUrl);
  }
}
