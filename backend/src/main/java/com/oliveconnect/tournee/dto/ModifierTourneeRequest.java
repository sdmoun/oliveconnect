package com.oliveconnect.tournee.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Nouvelle composition complète d'une tournée PLANIFIEE (PUT : on envoie l'état voulu,
 * le service calcule les récoltes et ressources ajoutées / retirées). La date n'est pas
 * modifiable : la changer remettrait en cause la disponibilité de toutes les ressources.
 */
public record ModifierTourneeRequest(
        @NotBlank String chefEquipeId,
        @NotEmpty List<String> recolteIds,
        @Valid List<AffectationRequest> ressources
) {
}
