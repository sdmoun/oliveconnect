package com.oliveconnect.donneeexterne.dto;

import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;

import java.time.Instant;

public record DonneeCapteurMaturiteResponse(
        String id,
        String vergerId,
        Instant date,
        double niveauMaturiteMesure,
        String capteurId
) {
    public static DonneeCapteurMaturiteResponse from(DonneeCapteurMaturite d) {
        return new DonneeCapteurMaturiteResponse(
                d.getId(), d.getVergerId(), d.getDate(), d.getNiveauMaturiteMesure(), d.getCapteurId()
        );
    }
}
