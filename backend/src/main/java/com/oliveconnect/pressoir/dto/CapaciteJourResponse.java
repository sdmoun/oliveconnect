package com.oliveconnect.pressoir.dto;

import java.time.LocalDate;

/**
 * Une journée du planning d'un pressoir : capacité qui s'applique (annoncée, sinon
 * habituelle), poids déjà reçu et place restante.
 */
public record CapaciteJourResponse(
        LocalDate jour,
        double capacite,
        boolean annoncee,
        String motif,
        double poidsRecu,
        double capaciteRestante
) {
}
