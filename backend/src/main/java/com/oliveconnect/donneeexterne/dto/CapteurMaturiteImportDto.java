package com.oliveconnect.donneeexterne.dto;

import java.time.Instant;

public record CapteurMaturiteImportDto(
        String vergerId,
        Instant date,
        Double niveauMaturiteMesure,
        String capteurId
) {
    public boolean estConforme() {
        return vergerId != null && !vergerId.isBlank()
                && date != null
                && niveauMaturiteMesure != null && niveauMaturiteMesure >= 0 && niveauMaturiteMesure <= 1
                && capteurId != null && !capteurId.isBlank();
    }
}
