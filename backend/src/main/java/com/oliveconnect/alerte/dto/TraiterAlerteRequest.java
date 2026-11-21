package com.oliveconnect.alerte.dto;

import com.oliveconnect.common.enums.StatutAlerte;
import jakarta.validation.constraints.NotNull;

public record TraiterAlerteRequest(
        @NotNull StatutAlerte statut
) {
}
