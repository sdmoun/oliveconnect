package com.oliveconnect.tournee.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record TerminerTourneeRequest(
        @NotEmpty @Valid List<QuantiteRecolteeDto> quantites
) {
}
