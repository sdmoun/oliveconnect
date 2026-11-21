package com.oliveconnect.utilisateur.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateUtilisateurRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        String telephone,
        String cin,
        String adresse
) {
}
