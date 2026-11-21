package com.oliveconnect.tournee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record AffectationRequest(
        @NotBlank String ressourceId,
        @NotNull Instant creneauDebut,
        @NotNull Instant creneauFin
) {
}
