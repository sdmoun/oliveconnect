package com.oliveconnect.recolte.service;

/**
 * Publié par RecolteService.annuler quand la récolte annulée était planifiée dans une
 * tournée. TourneeService l'écoute pour retirer la récolte de tournees.recolteIds.
 *
 * Pourquoi un événement plutôt qu'un appel direct : TourneeService dépend déjà de
 * RecolteService ; l'inverse créerait une dépendance circulaire. Le domaine récolte
 * annonce ce qui s'est passé sans connaître le domaine tournée. L'écouteur
 * (@EventListener) s'exécute de façon synchrone, dans le même appel : si le retrait
 * échoue, l'annulation échoue aussi.
 */
public record RecolteAnnuleeEvent(String recolteId, String tourneeId) {
}
