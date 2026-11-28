package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.entity.Tournee;

import java.time.Instant;
import java.util.List;

public record TourneeResponse(
        String id,
        Instant dateTournee,
        String responsableCollecteId,
        String chefEquipeId,
        StatutTournee statut,
        List<String> recolteIds,
        List<AffectationRessourceDto> ressourcesAffectees,
        double avancement,
        double quantiteTotaleRecoltee,
        Instant dateDebut,
        Instant dateFin
) {
    public static TourneeResponse from(Tournee t) {
        List<AffectationRessourceDto> ressources = t.getRessourcesAffectees().stream()
                .map(AffectationRessourceDto::from)
                .toList();
        return new TourneeResponse(
                t.getId(), t.getDateTournee(), t.getResponsableCollecteId(), t.getChefEquipeId(), t.getStatut(),
                t.getRecolteIds(), ressources, t.getAvancement(), t.getQuantiteTotaleRecoltee(),
                t.getDateDebut(), t.getDateFin()
        );
    }
}
