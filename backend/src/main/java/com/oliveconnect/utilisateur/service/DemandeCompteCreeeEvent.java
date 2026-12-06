package com.oliveconnect.utilisateur.service;

/**
 * Publié par UtilisateurService.create quand un agriculteur s'inscrit (compte EN_ATTENTE).
 * NotificationService l'écoute pour prévenir les administrateurs, qui valident les demandes
 * dans l'écran « Comptes ».
 *
 * Pourquoi un événement plutôt qu'un appel direct : NotificationService dépend déjà de
 * UtilisateurService (choix des destinataires) ; l'inverse créerait une dépendance
 * circulaire. Même principe que RecolteAnnuleeEvent. L'écouteur est synchrone : la
 * notification est écrite dans le même appel que l'inscription.
 */
public record DemandeCompteCreeeEvent(String utilisateurId, String prenom, String nom, String email) {
}
