package com.oliveconnect.donneeexterne.dto;

import java.util.ArrayList;
import java.util.List;

/** Référentiel variétés (III.2) — clé naturelle : nom. */
public record VarieteImportDto(
        String nom,
        String typeHuile,
        String periodeMaturiteTypique
) {
    public List<String> erreursConformite() {
        List<String> erreurs = new ArrayList<>();
        if (nom == null || nom.isBlank()) {
            erreurs.add("nom obligatoire");
        }
        if (typeHuile == null || typeHuile.isBlank()) {
            erreurs.add("typeHuile obligatoire");
        }
        return erreurs;
    }
}
