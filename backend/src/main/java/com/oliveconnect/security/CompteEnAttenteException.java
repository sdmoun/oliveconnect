package com.oliveconnect.security;

import org.springframework.security.authentication.DisabledException;

/**
 * Compte AGRICULTEUR auto-inscrit, pas encore validé par un administrateur —
 * distinct d'un compte désactivé (DisabledException générique) pour afficher
 * un message spécifique, uniquement après vérification du mot de passe (voir
 * StatutCompteUserDetailsChecker et SecurityConfig.authenticationProvider).
 */
public class CompteEnAttenteException extends DisabledException {
    public CompteEnAttenteException(String message) {
        super(message);
    }
}
