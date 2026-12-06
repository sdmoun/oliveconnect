package com.oliveconnect.statistique.dto;

import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import com.oliveconnect.statistique.entity.TypeStatistique;

import java.time.Instant;

/** Historique d'un verger, mois par mois (GET /api/statistiques/verger/{id}). */
public record StatistiqueAgregeeResponse(
        String id,
        TypeStatistique type,
        String cibleId,
        String periode,
        Double quantiteRecoltee,
        Double quantiteEstimee,
        Double rendementMoyen,
        Double delaiMoyenCollecteHeures,
        Instant calculeLe
) {
    public static StatistiqueAgregeeResponse from(StatistiqueAgregee s) {
        return new StatistiqueAgregeeResponse(s.getId(), s.getType(), s.getCibleId(), s.getPeriode(),
                s.getQuantiteRecoltee(), s.getQuantiteEstimee(), s.getRendementMoyen(),
                s.getDelaiMoyenCollecteHeures(), s.getCalculeLe());
    }
}
