package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.dto.GeoPointDto;

/**
 * Récolte d'une tournée, enrichie pour le terrain : le chef d'équipe retrouve la
 * quantité déjà constatée (saisie progressive) et le statut actuel du verger, qu'il
 * peut faire évoluer pendant la tournée.
 */
public record RecolteDetailDto(
        String id,
        String vergerId,
        String vergerNom,
        GeoPointDto vergerLocalisation,
        StatutVerger vergerStatut,
        String agriculteurNom,
        double quantiteEstimee,
        Double quantiteRecoltee
) {
}
