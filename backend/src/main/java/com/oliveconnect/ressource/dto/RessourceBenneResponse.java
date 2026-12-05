package com.oliveconnect.ressource.dto;

import com.oliveconnect.ressource.entity.Ressource;

/**
 * Vue minimale d'une benne disponible : alimente la liste déroulante "Benne" de l'écran
 * Réceptions au pressoir — RESPONSABLE_PRESSOIR n'a besoin ni du type (toujours BENNE ici),
 * ni du statut, ni des attributs spécifiques (voir RessourceResponse pour la vue complète,
 * réservée à RESPONSABLE_LOGISTIQUE/RESPONSABLE_COLLECTE/ADMINISTRATEUR).
 */
public record RessourceBenneResponse(String id, String libelle) {
    public static RessourceBenneResponse from(Ressource ressource) {
        return new RessourceBenneResponse(ressource.getId(), ressource.getLibelle());
    }
}
