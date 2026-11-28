package com.oliveconnect.ressource.dto;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.ressource.entity.Ressource;

import java.util.Map;

public record RessourceResponse(
        String id,
        TypeRessource type,
        String libelle,
        StatutRessource statut,
        String responsableLogistiqueId,
        Map<String, Object> attributsSpecifiques
) {
    public static RessourceResponse from(Ressource r) {
        return new RessourceResponse(
                r.getId(), r.getType(), r.getLibelle(), r.getStatut(),
                r.getResponsableLogistiqueId(), r.getAttributsSpecifiques()
        );
    }
}
