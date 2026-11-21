package com.oliveconnect.ressource.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record ReserverCreneauRequest(
        @NotNull Instant debut,
        @NotNull Instant fin,
        @NotBlank String tourneeId
) {
}
