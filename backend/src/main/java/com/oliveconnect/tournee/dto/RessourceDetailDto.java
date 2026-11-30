package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.TypeRessource;

public record RessourceDetailDto(
        String ressourceId,
        TypeRessource type,
        String libelle
) {
}
