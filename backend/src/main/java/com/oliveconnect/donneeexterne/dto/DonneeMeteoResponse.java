package com.oliveconnect.donneeexterne.dto;

import com.oliveconnect.donneeexterne.entity.DonneeMeteo;

import java.time.Instant;

public record DonneeMeteoResponse(
        String id,
        String vergerId,
        Instant date,
        double temperature,
        double pluviometrieMm,
        double humidite
) {
    public static DonneeMeteoResponse from(DonneeMeteo d) {
        return new DonneeMeteoResponse(
                d.getId(), d.getVergerId(), d.getDate(), d.getTemperature(), d.getPluviometrieMm(), d.getHumidite()
        );
    }
}
