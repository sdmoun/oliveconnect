package com.oliveconnect.alerte.dto;

import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.verger.dto.GeoPointDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateAlerteRequest(
        @NotBlank String vergerId,
        @NotNull TypeAlerte type,
        @NotBlank String description,
        @NotNull @Valid GeoPointDto geolocalisation
) {
}
