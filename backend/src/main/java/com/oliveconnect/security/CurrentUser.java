package com.oliveconnect.security;

import com.oliveconnect.common.enums.RoleUtilisateur;

public record CurrentUser(String id, RoleUtilisateur role) {

    public boolean isAgriculteur() {
        return role == RoleUtilisateur.AGRICULTEUR;
    }
}
