import { HttpClient } from '@angular/common/http';
import { Injectable, computed, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { RoleUtilisateur } from '../models/enums';
import { AuthResponse, LoginRequest, RegisterAgriculteurRequest, Utilisateur } from '../models/utilisateur.model';

const STORAGE_KEY = 'oliveconnect.auth';

interface StoredAuth {
  token: string;
  id: string;
  nom: string;
  prenom: string;
  email: string;
  role: RoleUtilisateur;
  /** Absent d'une session enregistrée avant l'aide en ligne : connu à la prochaine connexion. */
  visiteGuideeVue?: boolean;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly authState = signal<StoredAuth | null>(this.lireDepuisStockage());

  readonly utilisateur = computed(() => this.authState());
  readonly estConnecte = computed(() => this.authState() !== null);
  readonly role = computed(() => this.authState()?.role ?? null);
  readonly token = computed(() => this.authState()?.token ?? null);

  constructor(
    private readonly http: HttpClient,
    private readonly router: Router,
  ) {}

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${environment.apiUrl}/auth/login`, request)
      .pipe(tap((reponse) => this.enregistrerSession(reponse)));
  }

  /** Le compte créé est en attente de validation par la coopérative : pas de connexion automatique. */
  inscription(request: RegisterAgriculteurRequest): Observable<Utilisateur> {
    return this.http.post<Utilisateur>(`${environment.apiUrl}/auth/inscription`, request);
  }

  logout(): void {
    this.authState.set(null);
    localStorage.removeItem(STORAGE_KEY);
    this.router.navigate(['/connexion']);
  }

  /** Visite guidée suivie ou refusée : ne plus la proposer (PATCH, puis session locale à jour). */
  marquerVisiteGuideeVue(): Observable<void> {
    return this.http.patch<void>(`${environment.apiUrl}/utilisateurs/moi/visite-guidee`, null).pipe(
      tap(() => {
        const session = this.authState();
        if (session) {
          const majour = { ...session, visiteGuideeVue: true };
          this.authState.set(majour);
          localStorage.setItem(STORAGE_KEY, JSON.stringify(majour));
        }
      }),
    );
  }

  hasAnyRole(roles: RoleUtilisateur[]): boolean {
    const role = this.role();
    return role !== null && roles.includes(role);
  }

  private enregistrerSession(reponse: AuthResponse): void {
    const stored: StoredAuth = {
      token: reponse.token,
      id: reponse.id,
      nom: reponse.nom,
      prenom: reponse.prenom,
      email: reponse.email,
      role: reponse.role,
      visiteGuideeVue: reponse.visiteGuideeVue,
    };
    this.authState.set(stored);
    localStorage.setItem(STORAGE_KEY, JSON.stringify(stored));
  }

  private lireDepuisStockage(): StoredAuth | null {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as StoredAuth;
    } catch {
      return null;
    }
  }
}
