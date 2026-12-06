package com.oliveconnect.ressource.dto;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.tournee.entity.Tournee;

import java.time.Instant;
import java.util.List;

/**
 * Résultat d'un changement de statut : la ressource, et les tournées à venir (ou en
 * cours) qui la mobilisent encore. Non vide quand elle passe en maintenance / hors
 * service : leurs responsables de collecte et chefs d'équipe ont été prévenus.
 */
public record ChangementStatutResponse(RessourceResponse ressource, List<TourneeImpactee> tourneesImpactees) {

    public record TourneeImpactee(String id, Instant dateTournee, StatutTournee statut) {
    }

    public static ChangementStatutResponse from(Ressource ressource, List<Tournee> impactees) {
        return new ChangementStatutResponse(RessourceResponse.from(ressource), impactees.stream()
                .map(t -> new TourneeImpactee(t.getId(), t.getDateTournee(), t.getStatut())).toList());
    }
}
