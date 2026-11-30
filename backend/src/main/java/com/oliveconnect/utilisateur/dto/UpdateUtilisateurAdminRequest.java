package com.oliveconnect.utilisateur.dto;

import com.oliveconnect.common.enums.RoleUtilisateur;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Modification d'un compte par un administrateur : contrairement à
 * UpdateUtilisateurRequest (self-service, PUT /utilisateurs/moi), expose
 * email et role — ne jamais réutiliser ce DTO pour une mise à jour non-admin,
 * ce serait une escalade de privilège (un utilisateur changerait son propre rôle).
 */
public record UpdateUtilisateurAdminRequest(
        @NotBlank String nom,
        @NotBlank String prenom,
        String telephone,
        @NotBlank @Email String email,
        @NotNull RoleUtilisateur role,
        String pressoirId
) {
}
