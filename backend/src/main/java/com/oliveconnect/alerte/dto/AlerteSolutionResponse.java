package com.oliveconnect.alerte.dto;

import com.oliveconnect.alerte.service.AlerteSolution;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.common.enums.TypeRecolte;

import java.time.Instant;
import java.util.List;

/** Une ligne de GET /api/alertes/solutions : que proposer au responsable pour cette alerte. */
public record AlerteSolutionResponse(
        String alerteId,
        TypeAlerte type,
        String titre,
        String recommandation,
        String agriculteurNom,
        String agriculteurTelephone,
        List<RecolteProposee> recoltes,
        boolean inviterDeclaration
) {
    public record RecolteProposee(String id, StatutRecolte statut, TypeRecolte type, Instant dateSouhaitee,
                                  double quantiteEstimee, String tourneeId, Instant dateTournee) {
    }

    public static AlerteSolutionResponse from(AlerteSolution s) {
        return new AlerteSolutionResponse(
                s.alerte().getId(), s.alerte().getType(), s.titre(), s.recommandation(),
                s.agriculteur() != null ? s.agriculteur().getPrenom() + " " + s.agriculteur().getNom() : null,
                s.agriculteur() != null ? s.agriculteur().getTelephone() : null,
                s.recoltes().stream().map(r -> new RecolteProposee(r.getId(), r.getStatut(), r.getType(),
                        r.getDateSouhaitee(), r.getQuantiteEstimee(), r.getTourneeId(),
                        r.getTourneeId() != null ? s.datesTournees().get(r.getTourneeId()) : null)).toList(),
                s.inviterDeclaration());
    }
}
