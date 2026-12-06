package com.oliveconnect.ressource.dto;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.ressource.service.DisponibiliteRessource;

import java.util.Map;

/** Une ligne de GET /api/ressources/disponibilite : la ressource et sa disponibilité au jour demandé. */
public record DisponibiliteRessourceResponse(
        String id,
        TypeRessource type,
        String libelle,
        StatutRessource statut,
        boolean disponible,
        String motif,
        String tourneeId,
        Map<String, Object> attributsSpecifiques
) {
    public static DisponibiliteRessourceResponse from(DisponibiliteRessource d) {
        return new DisponibiliteRessourceResponse(
                d.ressource().getId(), d.ressource().getType(), d.ressource().getLibelle(),
                d.ressource().getStatut(), d.disponible(), d.motif(), d.tourneeId(),
                d.ressource().getAttributsSpecifiques());
    }
}
