package com.oliveconnect.verger.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record CreateVergerRequest(
        @NotBlank String nom,
        String agriculteurId,
        @NotNull @Valid GeoPointDto localisation,
        @Positive double superficie,
        @NotEmpty @Valid List<ParcelleDto> parcelles
) {
}
