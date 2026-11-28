package com.oliveconnect.alerte.dto;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.verger.dto.GeoPointDto;

import java.time.Instant;

public record AlerteResponse(
        String id,
        String vergerId,
        String vergerNom,
        String agriculteurId,
        TypeAlerte type,
        String description,
        GeoPointDto geolocalisation,
        StatutAlerte statut,
        Instant dateSignalement,
        String traitePar,
        Instant dateTraitement
) {
    public static AlerteResponse from(AlerteVerger a) {
        return new AlerteResponse(
                a.getId(), a.getVergerId(),
                a.getVergerSnapshot() != null ? a.getVergerSnapshot().getNom() : null,
                a.getAgriculteurId(), a.getType(), a.getDescription(),
                GeoPointDto.from(a.getGeolocalisation()), a.getStatut(),
                a.getDateSignalement(), a.getTraitePar(), a.getDateTraitement()
        );
    }
}
