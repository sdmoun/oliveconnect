package com.oliveconnect.recolte.dto;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.TypeRecolte;

import java.time.Instant;

/**
 * Vue enrichie d'une récolte (verger et agriculteur déjà résolus) pour les
 * écrans internes (file de validation, planifier une tournée) — évite un
 * aller-retour supplémentaire du frontend pour afficher le nom du verger et
 * de l'agriculteur.
 */
public record RecolteDetailResponse(
        String id,
        String vergerNom,
        String agriculteurNom,
        TypeRecolte type,
        StatutRecolte statut,
        Instant dateSouhaitee,
        double quantiteEstimee,
        Double quantiteRecoltee,
        String tourneeId,
        String commentaire,
        Instant dateCreation,
        Instant dateModification,
        /** Avertissement « Planifier tournée » : pluie mesurée sur le verger dans les dernières 24h. */
        boolean pluieRecente24h
) {
}
