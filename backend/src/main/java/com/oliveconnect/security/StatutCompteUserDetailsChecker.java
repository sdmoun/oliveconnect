package com.oliveconnect.security;

import com.oliveconnect.common.enums.StatutCompte;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsChecker;

/**
 * Remplace le AccountStatusUserDetailsChecker par défaut pour distinguer, parmi
 * les comptes "enabled=false", une demande d'inscription EN_ATTENTE (message
 * dédié) d'un compte simplement désactivé (message générique). Toujours
 * exécuté en post-authentication-check (après le mot de passe, voir
 * SecurityConfig) : le statut n'est révélé qu'une fois le mot de passe prouvé.
 */
public class StatutCompteUserDetailsChecker implements UserDetailsChecker {

    private final UserDetailsChecker delegue = new AccountStatusUserDetailsChecker();

    @Override
    public void check(UserDetails userDetails) {
        if (!userDetails.isEnabled() && userDetails instanceof CustomUserDetails custom
                && custom.getUtilisateur().getStatutCompte() == StatutCompte.EN_ATTENTE) {
            throw new CompteEnAttenteException("Compte en attente de validation par la coopérative");
        }
        delegue.check(userDetails);
    }
}
