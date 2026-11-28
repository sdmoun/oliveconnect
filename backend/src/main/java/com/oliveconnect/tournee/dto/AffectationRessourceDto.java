package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.tournee.entity.AffectationRessource;

import java.time.Instant;

public record AffectationRessourceDto(
        String ressourceId,
        TypeRessource type,
        Instant creneauDebut,
        Instant creneauFin
) {
    public static AffectationRessourceDto from(AffectationRessource a) {
        return new AffectationRessourceDto(a.getRessourceId(), a.getType(), a.getCreneauDebut(), a.getCreneauFin());
    }
}
