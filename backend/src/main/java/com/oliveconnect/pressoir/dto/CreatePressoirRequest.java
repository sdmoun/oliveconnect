package com.oliveconnect.pressoir.dto;

import com.oliveconnect.verger.dto.GeoPointDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreatePressoirRequest(
        @NotBlank String nom,
        @NotNull @Valid GeoPointDto localisation,
        @Positive double capaciteJournaliere,
        String responsablePressoirId
) {
}
