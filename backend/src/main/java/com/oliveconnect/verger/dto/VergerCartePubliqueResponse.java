package com.oliveconnect.verger.dto;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.VarieteSnapshot;
import com.oliveconnect.verger.entity.Verger;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Carte publique (Visiteur, sans authentification) : aucune donnée personnelle
 * (ni agriculteurId, ni parcelles) — seuls les noms de variétés d'olives (dédupliqués)
 * sont exposés, pour répondre à l'exigence « types d'olives » sur la carte.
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
    public static VergerCartePubliqueResponse from(Verger v, Instant dateDerniereMesureMaturite) {
        List<String> varietes = v.getParcelles().stream()
                .map(Parcelle::getVariete)
                .filter(Objects::nonNull)
                .map(VarieteSnapshot::getNom)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        return new VergerCartePubliqueResponse(
                v.getId(), v.getNom(), GeoPointDto.from(v.getLocalisation()), v.getStatut(), v.getNiveauMaturite(),
                dateDerniereMesureMaturite, varietes
        );
    }
}
