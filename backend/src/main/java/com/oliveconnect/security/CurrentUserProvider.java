package com.oliveconnect.security;

import com.oliveconnect.utilisateur.entity.Utilisateur;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Point unique pour connaître l'utilisateur authentifié (id + rôle) depuis un Service,
 * sans dépendre d'un paramètre Authentication transmis par le controller : le principal
 * (CustomUserDetails) porte déjà l'entité Utilisateur chargée par le filtre JWT.
 */
@Component
public class CurrentUserProvider {

    public CurrentUser get() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details)) {
            throw new IllegalStateException("Aucun utilisateur authentifié dans le contexte courant");
        }
        Utilisateur utilisateur = details.getUtilisateur();
        return new CurrentUser(utilisateur.getId(), utilisateur.getRole());
    }
}
