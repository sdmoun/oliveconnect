package com.oliveconnect.tournee.dto;

public record RecolteDetailDto(
        String id,
        String vergerNom,
        String agriculteurNom,
        double quantiteEstimee
) {
}
