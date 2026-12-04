package com.oliveconnect.donneeexterne.dto;

import java.time.Instant;

/**
 * Résultat du dernier import d'un fichier donné — supervision par
 * l'administrateur (écran « Imports »). Conservé en mémoire seulement : un
 * import a de toute façon lieu au démarrage de l'application (en plus du job
 * planifié), donc l'état est reconstitué dès le redémarrage.
 */
public record JournalImport(String fichier, Instant date, ResultatImport resultat) {
}
