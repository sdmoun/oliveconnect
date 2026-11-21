package com.oliveconnect.pressoir.dto;

import com.oliveconnect.common.enums.QualiteOlive;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateReceptionRequest(
        @NotBlank String tourneeId,
        @NotBlank String benneRessourceId,
        @Positive double poids,
        @NotNull QualiteOlive qualite
) {
}
