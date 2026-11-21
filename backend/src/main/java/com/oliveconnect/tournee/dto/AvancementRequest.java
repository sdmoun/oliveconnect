package com.oliveconnect.tournee.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

public record AvancementRequest(
        @DecimalMin("0.0") @DecimalMax("1.0") double avancement,
        double quantiteTotaleRecoltee
) {
}
