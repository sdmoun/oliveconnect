package com.oliveconnect.common.enums;

/**
 * Cycle de vie de la demande d'inscription (AGRICULTEUR, auto-inscription) —
 * distinct de {@code actif} qui gouverne, pour tout rôle, si le compte peut
 * se connecter à un instant donné (un compte VALIDE peut ensuite être
 * désactivé par un administrateur, indépendamment de cette demande).
 */
public enum StatutCompte {
    EN_ATTENTE,
    VALIDE,
    REFUSE
}
