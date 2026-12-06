package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;

public record RessourceDetailDto(
        String ressourceId,
        TypeRessource type,
        String libelle,
        /** État physique actuel : autre que DISPONIBLE = en panne, à remplacer si la tournée est planifiée. */
        StatutRessource statut
) {
}
