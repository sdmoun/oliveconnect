package com.oliveconnect.utilisateur.dto;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutCompte;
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
        StatutCompte statutCompte,
        ProfilUtilisateur profil,
        Instant dateCreation,
        boolean visiteGuideeVue
) {
    public static UtilisateurResponse from(Utilisateur u) {
        return new UtilisateurResponse(
                u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getTelephone(),
                u.getRole(), u.isActif(), u.getStatutCompte(), u.getProfil(), u.getDateCreation(),
                u.isVisiteGuideeVue()
        );
    }
}
