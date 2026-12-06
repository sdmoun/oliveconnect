package com.oliveconnect.pressoir.dto;

import com.oliveconnect.verger.dto.GeoPointDto;
import com.oliveconnect.pressoir.entity.Pressoir;

import java.time.LocalDate;

/**
 * Pressoir et sa charge pour un jour donné (aujourd'hui par défaut) : capacité
 * journalière, poids déjà reçu ce jour-là et capacité restante (jamais négative).
 */
public record PressoirResponse(
        String id,
        String nom,
        GeoPointDto localisation,
        double capaciteJournaliere,
        String responsablePressoirId,
        LocalDate jour,
        double poidsRecuDuJour,
        double capaciteRestanteDuJour
) {
    public static PressoirResponse from(Pressoir p, LocalDate jour, double poidsRecuDuJour) {
        return new PressoirResponse(
                p.getId(), p.getNom(), GeoPointDto.from(p.getLocalisation()), p.getCapaciteJournaliere(),
                p.getResponsablePressoirId(), jour, poidsRecuDuJour,
                Math.max(0, p.getCapaciteJournaliere() - poidsRecuDuJour)
        );
    }
}
