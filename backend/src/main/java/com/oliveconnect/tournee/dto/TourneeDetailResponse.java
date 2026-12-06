package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.StatutTournee;

import java.time.Instant;
import java.util.List;

/**
 * Vue enrichie d'une tournée pour l'écran « Tournées » (RESPONSABLE_COLLECTE,
 * RESPONSABLE_LOGISTIQUE, ADMINISTRATEUR) : un seul appel, déjà assemblé côté
 * serveur (TourneeService) avec des requêtes groupées — pas de GET séparé sur
 * /vergers, /recoltes, /utilisateurs ou /ressources côté client.
 */
public record TourneeDetailResponse(
        String id,
        Instant dateTournee,
        String chefEquipeId,
        String chefEquipeNom,
        StatutTournee statut,
        List<RecolteDetailDto> recoltes,
        List<RessourceDetailDto> ressources,
        double avancement,
        double quantiteTotaleRecoltee,
        Instant dateDebut,
        Instant dateFin
) {
}
