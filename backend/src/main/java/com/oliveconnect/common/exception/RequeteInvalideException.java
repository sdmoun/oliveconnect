package com.oliveconnect.common.exception;

/**
 * Requête rejetée pour une raison métier liée à sa forme (champ incohérent
 * avec un autre, valeur non autorisée pour ce contexte) — distincte
 * d'IllegalArgumentException, qui reste une exception technique générique
 * levée par du code bugué : la confondre avec une erreur de requête client
 * masquerait un vrai bug en "400 requête invalide" au lieu de le laisser
 * remonter en 500.
 */
public class RequeteInvalideException extends RuntimeException {

    public RequeteInvalideException(String message) {
        super(message);
    }
}
