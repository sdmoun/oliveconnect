import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { StatutTournee, StatutVerger } from '../models/enums';
import {
  AvancementRequest,
  ModifierTourneeRequest,
  PlanifierTourneeRequest,
  TerminerTourneeRequest,
  Tournee,
  TourneeDetail,
  TourneeRecevable,
} from '../models/tournee.model';

@Injectable({ providedIn: 'root' })
export class TourneeService {
  private readonly baseUrl = `${environment.apiUrl}/tournees`;

  constructor(private readonly http: HttpClient) {}

  planifier(request: PlanifierTourneeRequest): Observable<Tournee> {
    return this.http.post<Tournee>(this.baseUrl, request);
  }

  /** Écran « Tournées » : liste déjà enrichie (chef, récoltes, ressources), filtrée en base. */
  findAll(filtres?: { statut?: StatutTournee; du?: string; au?: string }): Observable<TourneeDetail[]> {
    const params: Record<string, string> = {};
    if (filtres?.statut) params['statut'] = filtres.statut;
    if (filtres?.du) params['du'] = filtres.du;
    if (filtres?.au) params['au'] = filtres.au;
    return this.http.get<TourneeDetail[]>(this.baseUrl, { params });
  }

  /** Vue enrichie, comme l'écran « Tournées » : vergers (nom + localisation), agriculteur, quantités. */
  mesTournees(): Observable<TourneeDetail[]> {
    return this.http.get<TourneeDetail[]>(`${this.baseUrl}/mes-tournees`);
  }

  /** Liste déroulante « Tournée » de l'écran Réceptions au pressoir — filtre EN_COURS/TERMINEE déjà appliqué côté serveur. */
  recevables(): Observable<TourneeRecevable[]> {
    return this.http.get<TourneeRecevable[]>(`${this.baseUrl}/recevables`);
  }

  demarrer(id: string): Observable<Tournee> {
    return this.http.patch<Tournee>(`${this.baseUrl}/${id}/demarrer`, {});
  }

  mettreAJourAvancement(id: string, request: AvancementRequest): Observable<Tournee> {
    return this.http.patch<Tournee>(`${this.baseUrl}/${id}/avancement`, request);
  }

  /** Statut constaté sur le terrain pour un verger de la tournée (EN_COURS_RECOLTE ou PROBLEME_SIGNALE). */
  mettreAJourStatutVerger(id: string, vergerId: string, statut: StatutVerger, motif?: string): Observable<StatutVerger> {
    return this.http.patch<StatutVerger>(`${this.baseUrl}/${id}/vergers/${vergerId}/statut`, { statut, motif });
  }

  terminer(id: string, request: TerminerTourneeRequest): Observable<Tournee> {
    return this.http.patch<Tournee>(`${this.baseUrl}/${id}/terminer`, request);
  }

  /** Écran « Modifier la tournée » : composition actuelle, déjà enrichie. */
  details(id: string): Observable<TourneeDetail> {
    return this.http.get<TourneeDetail>(`${this.baseUrl}/${id}/details`);
  }

  modifier(id: string, request: ModifierTourneeRequest): Observable<Tournee> {
    return this.http.put<Tournee>(`${this.baseUrl}/${id}`, request);
  }

  annuler(id: string): Observable<Tournee> {
    return this.http.patch<Tournee>(`${this.baseUrl}/${id}/annuler`, {});
  }
}
