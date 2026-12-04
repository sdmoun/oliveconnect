import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { RoleUtilisateur } from '../models/enums';
import {
  ChangerMotDePasseRequest,
  CreateUtilisateurRequest,
  ReinitialiserMotDePasseRequest,
  UpdateUtilisateurAdminRequest,
  UpdateUtilisateurRequest,
  Utilisateur,
} from '../models/utilisateur.model';

@Injectable({ providedIn: 'root' })
export class UtilisateurService {
  private readonly baseUrl = `${environment.apiUrl}/utilisateurs`;

  constructor(private readonly http: HttpClient) {}

  findByRole(role: RoleUtilisateur): Observable<Utilisateur[]> {
    return this.http.get<Utilisateur[]>(this.baseUrl, { params: { role } });
  }

  /** Écran admin « Comptes » : pour un non-admin, le backend ignore les filtres (toujours CHEF_EQUIPE actifs). */
  findAll(filtres?: { role?: RoleUtilisateur; actif?: boolean }): Observable<Utilisateur[]> {
    const params: Record<string, string> = {};
    if (filtres?.role) params['role'] = filtres.role;
    if (filtres?.actif !== undefined) params['actif'] = String(filtres.actif);
    return this.http.get<Utilisateur[]>(this.baseUrl, { params });
  }

  moi(): Observable<Utilisateur> {
    return this.http.get<Utilisateur>(`${this.baseUrl}/moi`);
  }

  /** Écran « Mon profil » : nom, prénom, téléphone — ni email ni rôle. */
  modifierMonProfil(request: UpdateUtilisateurRequest): Observable<Utilisateur> {
    return this.http.put<Utilisateur>(`${this.baseUrl}/moi`, request);
  }

  /** Écran « Mon profil » : exige l'ancien mot de passe (400 si faux), contrairement à la réinitialisation admin. */
  changerMonMotDePasse(request: ChangerMotDePasseRequest): Observable<void> {
    return this.http.patch<void>(`${this.baseUrl}/moi/mot-de-passe`, request);
  }

  /** Écran admin « Comptes » : demandes d'inscription agriculteur en attente. */
  demandesEnAttente(): Observable<Utilisateur[]> {
    return this.http.get<Utilisateur[]>(`${this.baseUrl}/demandes-en-attente`);
  }

  validerDemande(id: string): Observable<void> {
    return this.http.patch<void>(`${this.baseUrl}/${id}/valider`, {});
  }

  refuserDemande(id: string): Observable<void> {
    return this.http.patch<void>(`${this.baseUrl}/${id}/refuser`, {});
  }

  create(request: CreateUtilisateurRequest): Observable<Utilisateur> {
    return this.http.post<Utilisateur>(this.baseUrl, request);
  }

  updateAdmin(id: string, request: UpdateUtilisateurAdminRequest): Observable<Utilisateur> {
    return this.http.put<Utilisateur>(`${this.baseUrl}/${id}`, request);
  }

  activer(id: string): Observable<void> {
    return this.http.patch<void>(`${this.baseUrl}/${id}/activer`, {});
  }

  desactiver(id: string): Observable<void> {
    return this.http.patch<void>(`${this.baseUrl}/${id}/desactiver`, {});
  }

  reinitialiserMotDePasse(id: string, request: ReinitialiserMotDePasseRequest): Observable<void> {
    return this.http.patch<void>(`${this.baseUrl}/${id}/mot-de-passe`, request);
  }
}
