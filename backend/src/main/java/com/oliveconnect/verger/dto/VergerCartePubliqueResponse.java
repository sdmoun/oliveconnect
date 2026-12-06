package com.oliveconnect.verger.dto;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.entity.Verger;

import java.time.Instant;
import java.util.List;

/**
 * Carte publique (Visiteur, sans authentification) : aucune donnée personnelle
 * (ni agriculteurId, ni parcelles) — seuls les noms de variétés d'olives (dédupliqués)
 * sont exposés, pour répondre à l'exigence « types d'olives » sur la carte. Ces
 * variétés viennent de l'agrégation groupée sur la collection parcelles
 * (ParcelleService.resumerParVerger), pas d'un tableau embarqué.
 */
public record VergerCartePubliqueResponse(
        String id,
        String nom,
        GeoPointDto localisation,
        StatutVerger statut,
        double niveauMaturite,
        Instant dateDerniereMesureMaturite,
        List<String> varietes
) {
    public static VergerCartePubliqueResponse from(Verger v, ResumeParcelles resume) {
        return new VergerCartePubliqueResponse(
                v.getId(), v.getNom(), GeoPointDto.from(v.getLocalisation()), v.getStatut(), v.getNiveauMaturite(),
                v.getDateDerniereMesureMaturite(), resume.varietes()
        );
    }
}
