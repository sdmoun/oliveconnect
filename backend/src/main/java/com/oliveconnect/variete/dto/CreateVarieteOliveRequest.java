package com.oliveconnect.variete.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateVarieteOliveRequest(
        @NotBlank(message = "Le nom est obligatoire") String nom,
        @NotBlank(message = "Le type d'huile est obligatoire") String typeHuile,
        @NotBlank(message = "La période de maturité typique est obligatoire") String periodeMaturiteTypique
) {
}
