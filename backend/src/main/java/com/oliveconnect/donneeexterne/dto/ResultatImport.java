package com.oliveconnect.donneeexterne.dto;

import java.util.List;

/**
 * Journal d'un import : compte créés/mis à jour, les doublons ignorés (relevé
 * déjà présent pour le même vergerId + date — cf. 02-schema-nosql.md) et la
 * raison de chaque élément rejeté (non conforme).
 */
public record ResultatImport(int crees, int misAJour, int ignores, List<String> rejets) {

    public static ResultatImport vide() {
        return new ResultatImport(0, 0, 0, List.of());
    }
}
