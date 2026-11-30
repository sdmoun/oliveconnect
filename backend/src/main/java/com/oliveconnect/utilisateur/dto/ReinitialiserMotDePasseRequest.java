package com.oliveconnect.utilisateur.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReinitialiserMotDePasseRequest(
        @NotBlank @Size(min = 8, message = "le mot de passe doit contenir au moins 8 caractères") String nouveauMotDePasse
) {
}
