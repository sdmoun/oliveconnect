package com.oliveconnect.utilisateur.dto;

import com.oliveconnect.common.enums.RoleUtilisateur;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateUtilisateurRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, message = "le mot de passe doit contenir au moins 8 caractères") String motDePasse,
        String telephone,
        @NotNull RoleUtilisateur role,
        String cin,
        String adresse,
        String pressoirId
) {
}
