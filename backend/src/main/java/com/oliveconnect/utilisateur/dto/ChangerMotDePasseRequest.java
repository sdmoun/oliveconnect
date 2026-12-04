package com.oliveconnect.utilisateur.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Self-service (PATCH /utilisateurs/moi/mot-de-passe) : contrairement à la réinitialisation admin, exige l'ancien. */
public record ChangerMotDePasseRequest(
        @NotBlank(message = "l'ancien mot de passe est obligatoire") String ancienMotDePasse,
        @NotBlank @Size(min = 8, message = "le mot de passe doit contenir au moins 8 caractères") String nouveauMotDePasse
) {
}
