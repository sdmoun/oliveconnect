package com.oliveconnect.statistique.dto;

import com.oliveconnect.statistique.entity.StatistiqueAgregee;

import java.time.Instant;

public record StatistiqueAgregeeResponse(
        String id,
        String vergerId,
        String periode,
        Double rendementMoyen,
        Double delaiMoyenCollecteHeures,
        Double tauxRemplissageBennes,
        Instant calculeLe
) {
    public static StatistiqueAgregeeResponse from(StatistiqueAgregee s) {
        return new StatistiqueAgregeeResponse(
                s.getId(), s.getVergerId(), s.getPeriode(), s.getRendementMoyen(),
                s.getDelaiMoyenCollecteHeures(), s.getTauxRemplissageBennes(), s.getCalculeLe()
        );
    }
}
