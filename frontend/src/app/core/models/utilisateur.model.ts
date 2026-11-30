import { RoleUtilisateur } from './enums';

export interface ProfilUtilisateur {
  cin?: string;
  adresse?: string;
  pressoirId?: string;
}

export interface Utilisateur {
  id: string;
  nom: string;
  prenom: string;
  email: string;
  telephone?: string;
  role: RoleUtilisateur;
  actif: boolean;
  profil?: ProfilUtilisateur;
  dateCreation?: string;
}

export interface AuthResponse {
  token: string;
  type: string;
  id: string;
  nom: string;
  prenom: string;
  email: string;
  role: RoleUtilisateur;
}

export interface LoginRequest {
  email: string;
  motDePasse: string;
}

export interface RegisterAgriculteurRequest {
  nom: string;
  prenom: string;
  email: string;
  motDePasse: string;
  telephone?: string;
  cin?: string;
  adresse?: string;
}

/** Création d'un compte du personnel par un administrateur (POST /api/utilisateurs). */
export interface CreateUtilisateurRequest {
  nom: string;
  prenom: string;
  email: string;
  motDePasse: string;
  telephone?: string;
  role: RoleUtilisateur;
  cin?: string;
  adresse?: string;
  pressoirId?: string;
}

/** Modification d'un compte par un administrateur : contrairement au self-service, inclut email et rôle. */
export interface UpdateUtilisateurAdminRequest {
  nom: string;
  prenom: string;
  telephone?: string;
  email: string;
  role: RoleUtilisateur;
  pressoirId?: string;
}

export interface ReinitialiserMotDePasseRequest {
  nouveauMotDePasse: string;
}
