package com.oliveconnect.verger.dto;

import com.oliveconnect.verger.entity.Parcelle;

public record ParcelleResponse(
        String id,
        String vergerId,
        String nom,
        double superficie,
        int nombreArbres,
        double niveauMaturite,
        String varieteId,
        String varieteNom
) {
    public static ParcelleResponse from(Parcelle p) {
        return new ParcelleResponse(
                p.getId(), p.getVergerId(), p.getNom(), p.getSuperficie(), p.getNombreArbres(),
                p.getNiveauMaturite(),
                p.getVariete() != null ? p.getVariete().getVarieteId() : null,
                p.getVariete() != null ? p.getVariete().getNom() : null
        );
    }
}
