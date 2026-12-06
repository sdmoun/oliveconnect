package com.oliveconnect.verger.dto;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.entity.Verger;

import java.time.Instant;

/**
 * Les parcelles ne sont plus renvoyées ici (un verger peut en compter des
 * centaines) : seulement leur nombre. La liste complète s'obtient par
 * GET /api/vergers/{id}/parcelles.
 */
public record VergerResponse(
        String id,
        String nom,
        String agriculteurId,
        GeoPointDto localisation,
        double superficie,
        StatutVerger statut,
        double niveauMaturite,
        Instant dateDerniereMesureMaturite,
        long nombreParcelles,
        Instant dateCreation
) {
    public static VergerResponse from(Verger v, ResumeParcelles resume) {
        return new VergerResponse(
                v.getId(), v.getNom(), v.getAgriculteurId(), GeoPointDto.from(v.getLocalisation()),
                v.getSuperficie(), v.getStatut(), v.getNiveauMaturite(), v.getDateDerniereMesureMaturite(),
                resume.nombre(), v.getDateCreation()
        );
    }
}
