package com.oliveconnect.donneeexterne.dto;

import java.time.Instant;
import java.util.List;

/** Écran admin « Imports » : résultat du dernier import, un par fichier. */
public record JournalImportResponse(
        String fichier,
        Instant date,
        int crees,
        int misAJour,
        int ignores,
        List<String> rejets
) {
    public static JournalImportResponse from(JournalImport journal) {
        return new JournalImportResponse(
                journal.fichier(), journal.date(),
                journal.resultat().crees(), journal.resultat().misAJour(),
                journal.resultat().ignores(), journal.resultat().rejets()
        );
    }
}
