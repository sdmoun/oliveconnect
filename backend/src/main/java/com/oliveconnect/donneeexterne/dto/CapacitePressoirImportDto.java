package com.oliveconnect.donneeexterne.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Donnée dynamique (III.2) : capacité journalière courante d'un pressoir déjà
 * référencé (ex. réduite pendant une maintenance, 0 = fermé). Clé naturelle : nom —
 * ne crée jamais de pressoir, ne fait que mettre à jour un référentiel existant.
 */
public record CapacitePressoirImportDto(
        String nom,
        Double capaciteJournaliere
) {
    public List<String> erreursConformite() {
        List<String> erreurs = new ArrayList<>();
        if (nom == null || nom.isBlank()) {
            erreurs.add("nom obligatoire");
        }
        if (capaciteJournaliere == null) {
            erreurs.add("capaciteJournaliere obligatoire");
        } else if (capaciteJournaliere < 0) {
            erreurs.add("capaciteJournaliere doit être positive ou nulle");
        }
        return erreurs;
    }
}
