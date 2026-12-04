package com.oliveconnect.verger.dto;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.entity.Verger;

import java.time.Instant;
import java.util.List;

public record VergerResponse(
        String id,
        String nom,
        String agriculteurId,
        GeoPointDto localisation,
        double superficie,
        StatutVerger statut,
        double niveauMaturite,
        Instant dateDerniereMesureMaturite,
        List<ParcelleDto> parcelles,
        Instant dateCreation
) {
    public static VergerResponse from(Verger v) {
        return from(v, null);
    }

    /** dateDerniereMesureMaturite vient de donneesCapteurMaturite (time series) : pas un champ du verger. */
    public static VergerResponse from(Verger v, Instant dateDerniereMesureMaturite) {
        List<ParcelleDto> parcelles = v.getParcelles().stream()
                .map(p -> new ParcelleDto(
                        p.getId(), p.getNom(), p.getSuperficie(), p.getNombreArbres(),
                        p.getNiveauMaturite(), p.getVariete() != null ? p.getVariete().getVarieteId() : null
                ))
                .toList();
        return new VergerResponse(
                v.getId(), v.getNom(), v.getAgriculteurId(), GeoPointDto.from(v.getLocalisation()),
                v.getSuperficie(), v.getStatut(), v.getNiveauMaturite(), dateDerniereMesureMaturite,
                parcelles, v.getDateCreation()
        );
    }
}
