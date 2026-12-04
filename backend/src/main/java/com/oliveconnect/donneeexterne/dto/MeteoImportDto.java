package com.oliveconnect.donneeexterne.dto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Donnée dynamique météo (III.2) — le verger est référencé par (vergerNom,
 * agriculteurEmail), résolu en vergerId à l'import : le nom d'un verger
 * n'est pas unique entre agriculteurs.
 */
public record MeteoImportDto(
        String vergerNom,
        String agriculteurEmail,
        Instant date,
        Double temperature,
        Double pluviometrieMm,
        Double humidite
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
        if (temperature == null || temperature <= -30 || temperature >= 60) {
            erreurs.add("temperature obligatoire et dans ]-30, 60[");
        }
        if (pluviometrieMm == null || pluviometrieMm < 0) {
            erreurs.add("pluviometrieMm obligatoire et positive");
        }
        if (humidite == null || humidite < 0 || humidite > 100) {
            erreurs.add("humidite obligatoire et dans [0, 100]");
        }
        return erreurs;
    }
}
