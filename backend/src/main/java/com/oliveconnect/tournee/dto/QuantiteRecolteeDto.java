package com.oliveconnect.tournee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record QuantiteRecolteeDto(
        @NotBlank String recolteId,
        @Positive double quantiteRecoltee
) {
}
