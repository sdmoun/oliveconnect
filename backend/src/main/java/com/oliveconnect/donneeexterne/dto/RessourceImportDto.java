package com.oliveconnect.donneeexterne.dto;

import com.oliveconnect.common.enums.TypeRessource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Référentiel ressources (III.2) — clé naturelle : libelle. {@code type} est
 * lu en String (pas directement en {@link TypeRessource}) pour qu'une valeur
 * d'énumération inconnue dans le fichier soit rejetée élément par élément
 * (via {@link #erreursConformite()}) plutôt que de faire échouer tout le
 * fichier à la désérialisation Jackson.
 */
public record RessourceImportDto(
        String libelle,
        String type,
        Map<String, Object> attributsSpecifiques
) {
    public List<String> erreursConformite() {
        List<String> erreurs = new ArrayList<>();
        if (libelle == null || libelle.isBlank()) {
            erreurs.add("libelle obligatoire");
        }
        if (type == null || type.isBlank()) {
            erreurs.add("type obligatoire");
        } else if (!typeConnu(type)) {
            erreurs.add("type inconnu: " + type);
        }
        if (attributsSpecifiques != null && attributsSpecifiques.get("capaciteKg") != null) {
            Object capaciteKg = attributsSpecifiques.get("capaciteKg");
            if (!(capaciteKg instanceof Number nombre) || nombre.doubleValue() <= 0) {
                erreurs.add("capaciteKg doit être un nombre positif");
            }
        }
        return erreurs;
    }

    private boolean typeConnu(String valeur) {
        for (TypeRessource candidat : TypeRessource.values()) {
            if (candidat.name().equals(valeur)) {
                return true;
            }
        }
        return false;
    }

    public TypeRessource typeRessource() {
        return TypeRessource.valueOf(type);
    }
}
