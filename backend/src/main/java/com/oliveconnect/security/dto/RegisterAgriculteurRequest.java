package com.oliveconnect.security.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterAgriculteurRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, message = "le mot de passe doit contenir au moins 8 caractères") String motDePasse,
        String telephone,
        String cin,
        String adresse
) {
}
