package com.oliveconnect.pressoir.service;

import java.time.LocalDate;

/**
 * Le responsable d'un pressoir a communiqué sa capacité de traitement pour un jour
 * (ou l'a remise à la capacité habituelle : capaciteAnnoncee null). Écouté par
 * NotificationService pour prévenir les responsables de collecte, qui planifient les
 * tournées en conséquence. Événement plutôt qu'appel direct : NotificationService
 * dépend de UtilisateurService, qui dépend de PressoirService (dépendance circulaire).
 */
public record CapaciteAnnonceeEvent(String pressoirNom, LocalDate jour, Double capaciteAnnoncee,
                                    double capaciteHabituelle, String motif) {
}
