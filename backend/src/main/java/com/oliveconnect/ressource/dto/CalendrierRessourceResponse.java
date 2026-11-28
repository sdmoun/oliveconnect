package com.oliveconnect.ressource.dto;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;

import java.time.Instant;

/** Calendrier d'une ressource, reconstruit à partir de tournees.ressourcesAffectees (pas de stockage dupliqué). */
public record CalendrierRessourceResponse(
        String tourneeId,
        Instant dateTournee,
        StatutTournee statutTournee,
        Instant creneauDebut,
        Instant creneauFin
) {
    public static CalendrierRessourceResponse from(Tournee tournee, String ressourceId) {
        AffectationRessource affectation = tournee.getRessourcesAffectees().stream()
                .filter(a -> a.getRessourceId().equals(ressourceId))
                .findFirst()
                .orElse(null);
        return new CalendrierRessourceResponse(
                tournee.getId(), tournee.getDateTournee(), tournee.getStatut(),
                affectation != null ? affectation.getCreneauDebut() : null,
                affectation != null ? affectation.getCreneauFin() : null
        );
    }
}
