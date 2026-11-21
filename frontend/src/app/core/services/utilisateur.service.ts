import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { RoleUtilisateur } from '../models/enums';
import { Utilisateur } from '../models/utilisateur.model';

@Injectable({ providedIn: 'root' })
export class UtilisateurService {
  private readonly baseUrl = `${environment.apiUrl}/utilisateurs`;

  constructor(private readonly http: HttpClient) {}

  findByRole(role: RoleUtilisateur): Observable<Utilisateur[]> {
    return this.http.get<Utilisateur[]>(this.baseUrl, { params: { role } });
  }
}
