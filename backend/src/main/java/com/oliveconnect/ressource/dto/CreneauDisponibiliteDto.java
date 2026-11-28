package com.oliveconnect.ressource.dto;

import com.oliveconnect.ressource.entity.CreneauDisponibilite;

import java.time.Instant;

public record CreneauDisponibiliteDto(
        String id,
        Instant debut,
        Instant fin,
        String statut,
        String tourneeId
) {
    public static CreneauDisponibiliteDto from(CreneauDisponibilite c) {
        return new CreneauDisponibiliteDto(c.getId(), c.getDebut(), c.getFin(), c.getStatut(), c.getTourneeId());
    }
}
