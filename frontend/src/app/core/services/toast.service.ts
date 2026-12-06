import { Injectable, signal } from '@angular/core';

export interface Toast {
  id: number;
  message: string;
}

const DUREE_AFFICHAGE_MS = 5000;

/**
 * Messages éphémères (« toasts ») : confirmations d'une action de l'utilisateur
 * lui-même, qui n'ont pas leur place dans la liste des notifications (cloche).
 * Service racine : le toast survit à une navigation (ex. retour à « Mes récoltes »
 * juste après la déclaration).
 */
@Injectable({ providedIn: 'root' })
export class ToastService {
  private compteur = 0;
  readonly toasts = signal<Toast[]>([]);

  afficher(message: string): void {
    const id = ++this.compteur;
    this.toasts.update((liste) => [...liste, { id, message }]);
    setTimeout(() => this.fermer(id), DUREE_AFFICHAGE_MS);
  }

  fermer(id: number): void {
    this.toasts.update((liste) => liste.filter((t) => t.id !== id));
  }
}
