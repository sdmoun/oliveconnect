package com.oliveconnect.statistique.dto;

import com.oliveconnect.statistique.entity.StatistiqueAgregee;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Tableau de bord d'un mois, construit à partir de la vue matérialisée.
 *
 * vue = GLOBALE (responsable de collecte, administrateur) : chiffres de toute
 * l'exploitation, classement des vergers, tous les pressoirs.
 * vue = PRESSOIR (responsable du pressoir) : uniquement son pressoir, sans les
 * vergers (moindre privilège : il n'en a pas besoin).
 */
public record TableauDeBordResponse(
        String periode,
        String vue,
        Instant calculeLe,
        Indicateurs indicateurs,
        /** Mêmes indicateurs le mois précédent (null si rien n'a été calculé) : écarts ▲▼ côté écran. */
        Indicateurs precedent,
        List<PointTendance> tendance,
        List<PressoirStat> pressoirs,
        List<VergerStat> vergers
) {

    public record Indicateurs(
            Double quantiteRecoltee,
            Double quantiteEstimee,
            Integer nbRecoltes,
            Integer nbTourneesTerminees,
            Double delaiMoyenCollecteHeures,
            Double poidsRecu,
            Integer nbBennes,
            Double tauxRemplissageBennes,
            Double tauxUtilisationCapacite,
            Map<String, Double> repartitionQualite
    ) {
        public static Indicateurs from(StatistiqueAgregee s) {
            if (s == null) {
                return null;
            }
            return new Indicateurs(s.getQuantiteRecoltee(), s.getQuantiteEstimee(), s.getNbRecoltes(),
                    s.getNbTourneesTerminees(), s.getDelaiMoyenCollecteHeures(), s.getPoidsRecu(), s.getNbBennes(),
                    s.getTauxRemplissageBennes(), s.getTauxUtilisationCapacite(),
                    s.getRepartitionQualite() != null ? s.getRepartitionQualite() : Map.of());
        }
    }

    /** Un mois de la courbe d'évolution (0 pour un mois sans activité). */
    public record PointTendance(String periode, double quantiteRecoltee, double poidsRecu) {
    }

    public record PressoirStat(
            String pressoirId,
            String nom,
            double poidsRecu,
            int nbBennes,
            double capaciteCumulee,
            Double tauxUtilisationCapacite,
            Double tauxRemplissageBennes,
            Map<String, Double> repartitionQualite
    ) {
    }

    public record VergerStat(
            String vergerId,
            String nom,
            double quantiteRecoltee,
            double quantiteEstimee,
            Double rendementMoyen,
            Double delaiMoyenCollecteHeures
    ) {
    }
}
