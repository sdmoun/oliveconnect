package com.oliveconnect.tournee.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

import java.util.List;

/** quantites : saisie progressive facultative, récolte par récolte (voir TourneeService.mettreAJourAvancement). */
public record AvancementRequest(
        @DecimalMin("0.0") @DecimalMax("1.0") double avancement,
        double quantiteTotaleRecoltee,
        @Valid List<QuantiteRecolteeDto> quantites
) {
}
