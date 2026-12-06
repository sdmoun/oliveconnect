package com.oliveconnect.verger.dto;

import java.util.List;

/**
 * Résumé des parcelles d'un verger, calculé par une agrégation groupée
 * (ParcelleService.resumerParVerger) : ce dont la liste des vergers et la
 * carte publique ont besoin, sans charger les parcelles elles-mêmes.
 */
public record ResumeParcelles(long nombre, List<String> varietes) {

    public static final ResumeParcelles VIDE = new ResumeParcelles(0, List.of());
}
