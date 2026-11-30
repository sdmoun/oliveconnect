package com.oliveconnect.common.enums;

/**
 * État physique d'une ressource uniquement — la disponibilité pour une date
 * donnée se calcule (voir RessourceService.estDisponible), elle ne se stocke
 * pas : une ressource mobilisée sur une tournée ne doit pas devenir
 * indisponible pour toutes les autres dates.
 */
public enum StatutRessource {
    DISPONIBLE,
    MAINTENANCE,
    INDISPONIBLE
}
