package com.oliveconnect.pressoir.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Capacité de traitement annoncée pour un jour : 0 = pressoir fermé ce jour-là. */
public record AnnonceCapaciteRequest(@NotNull @PositiveOrZero Double capacite, @Size(max = 120) String motif) {
}
