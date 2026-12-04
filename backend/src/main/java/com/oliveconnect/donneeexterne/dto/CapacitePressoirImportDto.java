package com.oliveconnect.donneeexterne.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Donnée dynamique (III.2) : capacité disponible courante d'un pressoir déjà
 * référencé. Clé naturelle : nom — ne crée jamais de pressoir, ne fait que
 * mettre à jour un référentiel existant (vérifié par le service, qui connaît
 * seul le référentiel pour confronter nom et capaciteTotale).
 */
public record CapacitePressoirImportDto(
        String nom,
        Double capaciteDisponible
) {
    public List<String> erreursConformite() {
        List<String> erreurs = new ArrayList<>();
        if (nom == null || nom.isBlank()) {
            erreurs.add("nom obligatoire");
        }
        if (capaciteDisponible == null) {
            erreurs.add("capaciteDisponible obligatoire");
        } else if (capaciteDisponible < 0) {
            erreurs.add("capaciteDisponible doit être positive ou nulle");
        }
        return erreurs;
    }
}
