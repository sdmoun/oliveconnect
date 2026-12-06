package com.oliveconnect.ressource.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** Modification d'une ressource : libellé et attributs propres à son type (le type ne change pas). */
public record UpdateRessourceRequest(
        @NotBlank @Size(max = 80) String libelle,
        Map<String, Object> attributsSpecifiques
) {
}
