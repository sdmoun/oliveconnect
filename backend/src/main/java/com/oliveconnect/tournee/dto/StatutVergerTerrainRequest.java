package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.StatutVerger;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Statut d'un verger constaté sur le terrain par le chef d'équipe pendant sa tournée.
 * motif : obligatoire pour PROBLEME_SIGNALE (repris dans les notifications).
 */
public record StatutVergerTerrainRequest(@NotNull StatutVerger statut, @Size(max = 200) String motif) {
}
