package com.oliveconnect.pressoir.dto;

import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.verger.dto.GeoPointDto;

public record PressoirResponse(
        String id,
        String nom,
        GeoPointDto localisation,
        double capaciteTotale,
        double capaciteDisponible,
        String responsablePressoirId
) {
    public static PressoirResponse from(Pressoir p) {
        return new PressoirResponse(
                p.getId(), p.getNom(), GeoPointDto.from(p.getLocalisation()),
                p.getCapaciteTotale(), p.getCapaciteDisponible(), p.getResponsablePressoirId()
        );
    }
}
