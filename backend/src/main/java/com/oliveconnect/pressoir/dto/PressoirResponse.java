package com.oliveconnect.pressoir.dto;

import com.oliveconnect.verger.dto.GeoPointDto;
import com.oliveconnect.pressoir.entity.ChargePressoir;
import com.oliveconnect.pressoir.entity.Pressoir;

import java.time.LocalDate;

/**
 * Pressoir et sa charge pour un jour donné (aujourd'hui par défaut) :
 * capaciteJournaliere = capacité habituelle ; capaciteDuJour = celle qui s'applique ce
 * jour-là (annoncée par le responsable du pressoir, sinon l'habituelle) ; poids déjà
 * reçu et capacité restante (jamais négative).
 */
public record PressoirResponse(
        String id,
        String nom,
        GeoPointDto localisation,
        double capaciteJournaliere,
        String responsablePressoirId,
        LocalDate jour,
        double poidsRecuDuJour,
        double capaciteDuJour,
        String motifCapaciteDuJour,
        double capaciteRestanteDuJour
) {
    public static PressoirResponse from(Pressoir p, LocalDate jour, ChargePressoir charge) {
        double poidsRecu = charge != null ? charge.getPoidsRecu() : 0;
        double capacite = charge != null && charge.getCapaciteAnnoncee() != null
                ? charge.getCapaciteAnnoncee() : p.getCapaciteJournaliere();
        return new PressoirResponse(
                p.getId(), p.getNom(), GeoPointDto.from(p.getLocalisation()), p.getCapaciteJournaliere(),
                p.getResponsablePressoirId(), jour, poidsRecu, capacite,
                charge != null && charge.getCapaciteAnnoncee() != null ? charge.getMotifCapacite() : null,
                Math.max(0, capacite - poidsRecu)
        );
    }
}
