package com.oliveconnect.tournee.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

import java.util.List;

/**
 * quantites : saisie progressive facultative, récolte par récolte (voir
 * TourneeService.mettreAJourAvancement). Pas de quantiteTotaleRecoltee ici :
 * c'est un total calculé côté serveur (somme des quantités par récolte),
 * jamais saisi par le client.
 */
public record AvancementRequest(
        @DecimalMin("0.0") @DecimalMax("1.0") double avancement,
        @Valid List<QuantiteRecolteeDto> quantites
) {
}
