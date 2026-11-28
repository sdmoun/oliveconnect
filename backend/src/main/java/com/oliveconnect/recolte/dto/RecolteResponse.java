package com.oliveconnect.recolte.dto;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.recolte.entity.Recolte;

import java.time.Instant;

public record RecolteResponse(
        String id,
        String vergerId,
        String agriculteurId,
        TypeRecolte type,
        StatutRecolte statut,
        Instant dateSouhaitee,
        double quantiteEstimee,
        Double quantiteRecoltee,
        String tourneeId,
        String commentaire,
        Instant dateCreation,
        Instant dateModification
) {
    public static RecolteResponse from(Recolte r) {
        return new RecolteResponse(
                r.getId(), r.getVergerId(), r.getAgriculteurId(), r.getType(), r.getStatut(),
                r.getDateSouhaitee(), r.getQuantiteEstimee(), r.getQuantiteRecoltee(), r.getTourneeId(),
                r.getCommentaire(), r.getDateCreation(), r.getDateModification()
        );
    }
}
