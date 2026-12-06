package com.oliveconnect.alerte.service;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.utilisateur.entity.Utilisateur;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Solution proposée au responsable de collecte pour une alerte ouverte, selon son type.
 *
 * @param recoltes         récoltes encore actives (DEMANDEE, VALIDEE, PLANIFIEE) du verger
 * @param datesTournees    tourneeId → date, pour les récoltes déjà planifiées
 * @param inviterDeclaration vrai s'il faut une récolte et que l'agriculteur n'en a déclaré aucune
 */
public record AlerteSolution(
        AlerteVerger alerte,
        String titre,
        String recommandation,
        Utilisateur agriculteur,
        List<Recolte> recoltes,
        Map<String, Instant> datesTournees,
        boolean inviterDeclaration
) {
}
