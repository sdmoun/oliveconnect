package com.oliveconnect.tournee.dto;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.entity.Tournee;

import java.time.Instant;
import java.util.List;

/**
 * Vue d'une tournée recevable au pressoir (EN_COURS ou TERMINEE) : alimente l'écran
 * Réceptions au pressoir. Contient ce dont le responsable a besoin pour saisir une
 * réception sans se tromper : les bennes de CETTE tournée (avec leur libellé) et le
 * poids attendu. Pas les agriculteurs ni les vergers (voir TourneeDetailResponse pour
 * la vue complète, réservée à RESPONSABLE_COLLECTE/LOGISTIQUE).
 *
 * poidsAttendu : somme, sur les récoltes de la tournée, de la quantité récoltée si le
 * chef d'équipe l'a saisie, sinon de la quantité estimée par l'agriculteur.
 */
public record TourneeRecevableResponse(
        String id,
        Instant dateTournee,
        String chefEquipeNom,
        StatutTournee statut,
        List<BenneTournee> bennes,
        double poidsAttendu
) {
    public record BenneTournee(String id, String libelle) {
    }

    public static TourneeRecevableResponse from(Tournee tournee, String chefEquipeNom,
                                                List<BenneTournee> bennes, double poidsAttendu) {
        return new TourneeRecevableResponse(tournee.getId(), tournee.getDateTournee(), chefEquipeNom,
                tournee.getStatut(), bennes, poidsAttendu);
    }
}
