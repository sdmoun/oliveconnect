package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.entity.Tournee;

import java.time.Instant;

/**
 * Vue minimale d'une tournée recevable au pressoir (EN_COURS ou TERMINEE) : alimente la
 * liste déroulante "Tournée" de l'écran Réceptions au pressoir — RESPONSABLE_PRESSOIR n'a
 * besoin de rien de plus (ni des récoltes, ni des ressources affectées : voir
 * TourneeDetailResponse pour la vue complète, réservée à RESPONSABLE_COLLECTE/LOGISTIQUE).
 */
public record TourneeRecevableResponse(
        String id,
        Instant dateTournee,
        String chefEquipeNom,
        StatutTournee statut
) {
    public static TourneeRecevableResponse from(Tournee tournee, String chefEquipeNom) {
        return new TourneeRecevableResponse(tournee.getId(), tournee.getDateTournee(), chefEquipeNom, tournee.getStatut());
    }
}
