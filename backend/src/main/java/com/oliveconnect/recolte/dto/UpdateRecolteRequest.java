package com.oliveconnect.recolte.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;

public record UpdateRecolteRequest(
        @NotNull Instant dateSouhaitee,
        @Positive double quantiteEstimee,
        String commentaire
) {
}
