package com.oliveconnect.donneeexterne.dto;

import java.util.ArrayList;
import java.util.List;

/** Référentiel pressoirs (III.2) — clé naturelle : nom. */
public record PressoirImportDto(
        String nom,
        Double longitude,
        Double latitude,
        Double capaciteTotale
) {
    public List<String> erreursConformite() {
        List<String> erreurs = new ArrayList<>();
        if (nom == null || nom.isBlank()) {
            erreurs.add("nom obligatoire");
        }
        if (longitude == null) {
            erreurs.add("longitude obligatoire");
        } else if (longitude < -180 || longitude > 180) {
            erreurs.add("longitude hors limites [-180, 180]");
        }
        if (latitude == null) {
            erreurs.add("latitude obligatoire");
        } else if (latitude < -90 || latitude > 90) {
            erreurs.add("latitude hors limites [-90, 90]");
        }
        if (capaciteTotale == null) {
            erreurs.add("capaciteTotale obligatoire");
        } else if (capaciteTotale <= 0) {
            erreurs.add("capaciteTotale doit être positive");
        }
        return erreurs;
    }
}
