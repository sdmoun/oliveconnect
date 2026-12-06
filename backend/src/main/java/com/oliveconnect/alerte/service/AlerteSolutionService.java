package com.oliveconnect.alerte.service;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.service.RecolteService;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.service.TourneeService;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Règle métier « que faire face à cette alerte ? », selon son type :
 * - MATURITE_OPTIMALE → planifier la récolte (valider la demande, planifier une tournée,
 *   ou inviter l'agriculteur à déclarer s'il n'y a aucune demande) ;
 * - RAVAGEUR → récolte anticipée (mêmes actions, en urgence) + traitement ;
 * - PLUIE → reporter une récolte dont la tournée est imminente ;
 * - AUTRE → contacter l'agriculteur.
 *
 * Calcul groupé pour toutes les alertes ouvertes : une requête par collection
 * (alertes, recoltes $in, tournees $in, utilisateurs $in), jamais une par alerte.
 */
@Service
public class AlerteSolutionService {

    /** Une tournée prévue dans ce délai après une pluie ramasserait des olives encore mouillées. */
    static final Duration DELAI_SECHAGE = Duration.ofHours(48);

    private final AlerteVergerService alerteVergerService;
    private final RecolteService recolteService;
    private final TourneeService tourneeService;
    private final UtilisateurService utilisateurService;

    public AlerteSolutionService(AlerteVergerService alerteVergerService, RecolteService recolteService,
                                 TourneeService tourneeService, UtilisateurService utilisateurService) {
        this.alerteVergerService = alerteVergerService;
        this.recolteService = recolteService;
        this.tourneeService = tourneeService;
        this.utilisateurService = utilisateurService;
    }

    public List<AlerteSolution> pourAlertesOuvertes() {
        List<AlerteVerger> alertes = alerteVergerService.findOuvertes();
        if (alertes.isEmpty()) {
            return List.of();
        }
        Set<String> vergerIds = alertes.stream().map(AlerteVerger::getVergerId).collect(Collectors.toSet());
        Map<String, List<Recolte>> recoltesParVerger = recolteService.findActivesParVergers(vergerIds).stream()
                .sorted(Comparator.comparing(Recolte::getDateSouhaitee))
                .collect(Collectors.groupingBy(Recolte::getVergerId));

        Set<String> tourneeIds = recoltesParVerger.values().stream().flatMap(List::stream)
                .map(Recolte::getTourneeId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, Instant> datesTournees = tourneeService.findAllById(tourneeIds).stream()
                .collect(Collectors.toMap(Tournee::getId, Tournee::getDateTournee));

        Map<String, Utilisateur> agriculteurs = utilisateurService.findAllById(
                        alertes.stream().map(AlerteVerger::getAgriculteurId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));

        Instant maintenant = Instant.now();
        return alertes.stream().map(alerte -> construire(alerte,
                recoltesParVerger.getOrDefault(alerte.getVergerId(), List.of()),
                datesTournees, agriculteurs.get(alerte.getAgriculteurId()), maintenant)).toList();
    }

    AlerteSolution construire(AlerteVerger alerte, List<Recolte> recoltes, Map<String, Instant> datesTournees,
                              Utilisateur agriculteur, Instant maintenant) {
        Map<String, Instant> datesUtiles = recoltes.stream().map(Recolte::getTourneeId).filter(Objects::nonNull)
                .filter(datesTournees::containsKey)
                .collect(Collectors.toMap(Function.identity(), datesTournees::get, (a, b) -> a));
        String etat = etatDesRecoltes(recoltes, datesUtiles);

        return switch (alerte.getType()) {
            case MATURITE_OPTIMALE -> new AlerteSolution(alerte, "Planifier la récolte",
                    "Les olives sont à maturité optimale : les récolter dans les prochains jours préserve "
                            + "la qualité de l'huile. " + etat,
                    agriculteur, recoltes, datesUtiles, recoltes.isEmpty());
            case RAVAGEUR -> new AlerteSolution(alerte, "Récolte anticipée",
                    "Une attaque de ravageurs (ex. mouche de l'olive) fait chuter le rendement et la qualité : "
                            + "prévoyez une récolte rapide (urgente) et prévenez l'agriculteur pour un traitement "
                            + "des arbres. " + etat,
                    agriculteur, recoltes, datesUtiles, recoltes.isEmpty());
            case PLUIE -> pluie(alerte, recoltes, datesUtiles, agriculteur, maintenant);
            case AUTRE -> new AlerteSolution(alerte, "Contacter l'agriculteur",
                    "Prenez contact avec l'agriculteur pour qualifier le problème, puis marquez l'alerte traitée "
                            + "ou ignorée. " + etat,
                    agriculteur, recoltes, datesUtiles, false);
        };
    }

    private AlerteSolution pluie(AlerteVerger alerte, List<Recolte> recoltes, Map<String, Instant> datesTournees,
                                 Utilisateur agriculteur, Instant maintenant) {
        Instant limite = maintenant.plus(DELAI_SECHAGE);
        List<Recolte> imminentes = recoltes.stream()
                .filter(r -> r.getStatut() == StatutRecolte.PLANIFIEE && r.getTourneeId() != null)
                .filter(r -> {
                    Instant date = datesTournees.get(r.getTourneeId());
                    return date != null && date.isBefore(limite);
                })
                .toList();
        String recommandation = "Des olives récoltées mouillées fermentent et dégradent la qualité de l'huile : "
                + "attendez 24 à 48 h après la pluie avant de récolter. ";
        recommandation += imminentes.isEmpty()
                ? "Aucune tournée n'est prévue sur ce verger dans les 48 h : rien à reporter."
                : "Une tournée est prévue le " + FuseauMetier.formaterJour(datesTournees.get(imminentes.get(0).getTourneeId()))
                        + " : modifiez-la pour en retirer cette récolte (elle restera validée et pourra être replanifiée).";
        return new AlerteSolution(alerte, "Reporter la récolte", recommandation, agriculteur, recoltes,
                datesTournees, false);
    }

    /** Phrase qui résume où en sont les récoltes du verger et la prochaine étape. */
    private static String etatDesRecoltes(List<Recolte> recoltes, Map<String, Instant> datesTournees) {
        if (recoltes.isEmpty()) {
            return "Aucune demande de récolte sur ce verger : invitez l'agriculteur à en déclarer une.";
        }
        if (recoltes.stream().anyMatch(r -> r.getStatut() == StatutRecolte.DEMANDEE)) {
            return "Une demande attend votre validation : validez-la, puis planifiez une tournée.";
        }
        if (recoltes.stream().anyMatch(r -> r.getStatut() == StatutRecolte.VALIDEE)) {
            return "Une récolte validée attend d'être planifiée : planifiez une tournée.";
        }
        Recolte planifiee = recoltes.get(0);
        Instant date = datesTournees.get(planifiee.getTourneeId());
        return date != null
                ? "Une tournée est déjà prévue le " + FuseauMetier.formaterJour(date) + "."
                : "Une tournée est déjà prévue.";
    }
}
