package com.oliveconnect.donneeexterne.dto;

import java.time.Instant;

public record MeteoImportDto(
        String vergerId,
        Instant date,
        Double temperature,
        Double pluviometrieMm,
        Double humidite
) {
    public boolean estConforme() {
        return vergerId != null && !vergerId.isBlank()
                && date != null
                && temperature != null && temperature > -30 && temperature < 60
                && pluviometrieMm != null && pluviometrieMm >= 0
                && humidite != null && humidite >= 0 && humidite <= 100;
    }
}
