package com.oliveconnect.security.dto;

import com.oliveconnect.common.enums.RoleUtilisateur;

public record AuthResponse(
        String token,
        String type,
        String id,
        String nom,
        String prenom,
        String email,
        RoleUtilisateur role,
        boolean visiteGuideeVue
) {
    public static AuthResponse of(String token, com.oliveconnect.utilisateur.entity.Utilisateur u) {
        return new AuthResponse(token, "Bearer", u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getRole(),
                u.isVisiteGuideeVue());
    }
}
