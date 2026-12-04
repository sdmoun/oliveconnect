package com.oliveconnect.donneeexterne.dto;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.entity.Verger;

import java.util.List;

/**
 * Panneau « Détail du verger » : dernière météo et historique récent
 * (maturité, météo), assemblés à partir des deux collections time series.
 */
public record DetailVergerResponse(
        String vergerId,
        String vergerNom,
        StatutVerger statut,
        double niveauMaturite,
        DonneeMeteoResponse derniereMeteo,
        List<DonneeCapteurMaturiteResponse> dixDerniersMaturite,
        List<DonneeMeteoResponse> dixDerniersMeteo
) {
    public static DetailVergerResponse of(Verger verger, DonneeMeteoResponse derniereMeteo,
                                           List<DonneeCapteurMaturiteResponse> dixDerniersMaturite,
                                           List<DonneeMeteoResponse> dixDerniersMeteo) {
        return new DetailVergerResponse(
                verger.getId(), verger.getNom(), verger.getStatut(), verger.getNiveauMaturite(),
                derniereMeteo, dixDerniersMaturite, dixDerniersMeteo
        );
    }
}
