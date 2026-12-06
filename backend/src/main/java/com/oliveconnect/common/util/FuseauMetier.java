package com.oliveconnect.common.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Fuseau unique utilisé pour déterminer « la journée » d'un {@code Instant}
 * (date d'une tournée, calcul début/fin de journée pour la disponibilité
 * d'une ressource). Fixé à {@code Africa/Tunis} plutôt que
 * {@code ZoneId.systemDefault()} : la frontière du jour ne doit pas dépendre
 * du fuseau de l'OS de la machine qui exécute le serveur (poste de
 * développement vs serveur Ubuntu de déploiement) — sans quoi une même
 * tournée pourrait être rattachée à des jours différents selon où tourne
 * l'application.
 */
public final class FuseauMetier {

    public static final ZoneId ZONE = ZoneId.of("Africa/Tunis");

    private static final DateTimeFormatter FORMAT_JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZONE);

    /** Jour calendaire de l'instant dans le fuseau métier (ex. compteur de capacité journalière). */
    public static LocalDate jour(Instant instant) {
        return instant.atZone(ZONE).toLocalDate();
    }

    /** Jour au format jj/mm/aaaa dans le fuseau métier (messages de notification). */
    public static String formaterJour(Instant instant) {
        return FORMAT_JOUR.format(instant);
    }

    private FuseauMetier() {
    }
}
