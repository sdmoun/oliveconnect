package com.oliveconnect.donneeexterne.dto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Donnée dynamique capteur de maturité (III.2) — le verger est référencé
 * par (vergerNom, agriculteurEmail), résolu en vergerId à l'import : le
 * nom d'un verger n'est pas unique entre agriculteurs.
 */
public record CapteurMaturiteImportDto(
        String vergerNom,
        String agriculteurEmail,
        Instant date,
        Double niveauMaturiteMesure,
        String capteurId
) {
    public List<String> erreursConformite() {
        List<String> erreurs = new ArrayList<>();
        if (vergerNom == null || vergerNom.isBlank()) {
            erreurs.add("vergerNom obligatoire");
        }
        if (agriculteurEmail == null || agriculteurEmail.isBlank()) {
            erreurs.add("agriculteurEmail obligatoire");
        }
        if (date == null) {
            erreurs.add("date obligatoire");
        }
        if (niveauMaturiteMesure == null || niveauMaturiteMesure < 0 || niveauMaturiteMesure > 1) {
            erreurs.add("niveauMaturiteMesure obligatoire et dans [0, 1]");
        }
        if (capteurId == null || capteurId.isBlank()) {
            erreurs.add("capteurId obligatoire");
        }
        return erreurs;
    }
}
