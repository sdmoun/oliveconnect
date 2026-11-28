package com.oliveconnect.utilisateur.dto;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;

import java.time.Instant;

public record UtilisateurResponse(
        String id,
        String nom,
        String prenom,
        String email,
        String telephone,
        RoleUtilisateur role,
        boolean actif,
        ProfilUtilisateur profil,
        Instant dateCreation
) {
    public static UtilisateurResponse from(Utilisateur u) {
        return new UtilisateurResponse(
                u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getTelephone(),
                u.getRole(), u.isActif(), u.getProfil(), u.getDateCreation()
        );
    }
}
