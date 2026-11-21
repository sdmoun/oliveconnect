package com.oliveconnect.recolte.dto;

import com.oliveconnect.common.enums.TypeRecolte;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;

public record CreateRecolteRequest(
        @NotBlank String vergerId,
        @NotNull TypeRecolte type,
        @NotNull Instant dateSouhaitee,
        @Positive double quantiteEstimee,
        String commentaire
) {
}
