package com.oliveconnect.ressource.dto;

import com.oliveconnect.common.enums.TypeRessource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record CreateRessourceRequest(
        @NotNull TypeRessource type,
        @NotBlank String libelle,
        String responsableLogistiqueId,
        Map<String, Object> attributsSpecifiques
) {
}
