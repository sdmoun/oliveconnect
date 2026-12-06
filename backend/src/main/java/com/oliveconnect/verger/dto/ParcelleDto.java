package com.oliveconnect.verger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

public record ParcelleDto(
        @NotBlank String nom,
        @PositiveOrZero double superficie,
        @PositiveOrZero int nombreArbres,
        double niveauMaturite,
        @NotBlank String varieteId
) {
}
