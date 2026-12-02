package com.oliveconnect.tournee.dto;

import com.oliveconnect.verger.dto.GeoPointDto;

public record RecolteDetailDto(
        String id,
        String vergerNom,
        GeoPointDto vergerLocalisation,
        String agriculteurNom,
        double quantiteEstimee
) {
}
