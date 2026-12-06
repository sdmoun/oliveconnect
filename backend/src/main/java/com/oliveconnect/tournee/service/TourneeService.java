package com.oliveconnect.tournee.service;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.AccessDeniedBusinessException;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.RequeteInvalideException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.notification.service.NotificationService;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.service.RecolteAnnuleeEvent;
import com.oliveconnect.recolte.service.RecolteService;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.service.RessourceService;
import com.oliveconnect.security.CurrentUser;
import com.oliveconnect.security.CurrentUserProvider;
import com.oliveconnect.statistique.service.StatistiqueAggregationService;
import com.oliveconnect.tournee.dto.AffectationRequest;
import com.oliveconnect.tournee.dto.AvancementRequest;
import com.oliveconnect.tournee.dto.ModifierTourneeRequest;
import com.oliveconnect.tournee.dto.PlanifierTourneeRequest;
import com.oliveconnect.tournee.dto.QuantiteRecolteeDto;
import com.oliveconnect.tournee.dto.RecolteDetailDto;
import com.oliveconnect.tournee.dto.RessourceDetailDto;
import com.oliveconnect.tournee.dto.TerminerTourneeRequest;
import com.oliveconnect.tournee.dto.TourneeDetailResponse;
import com.oliveconnect.tournee.dto.TourneeRecevableResponse;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import com.oliveconnect.verger.dto.GeoPointDto;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Service
public class TourneeService {

    private static final Logger log = LoggerFactory.getLogger(TourneeService.class);

    private final TourneeRepository tourneeRepository;
    private final RecolteService recolteService;
    private final RessourceService ressourceService;
    private final UtilisateurService utilisateurService;
    private final VergerService vergerService;
    private final NotificationService notificationService;
    private final CurrentUserProvider currentUserProvider;
    private final StatistiqueAggregationService statistiqueAggregationService;

    public TourneeService(TourneeRepository tourneeRepository,
                           RecolteService recolteService,
                           RessourceService ressourceService,
                           UtilisateurService utilisateurService,
                           VergerService vergerService,
                           NotificationService notificationService,
                           CurrentUserProvider currentUserProvider,
                           StatistiqueAggregationService statistiqueAggregationService) {
        this.tourneeRepository = tourneeRepository;
        this.recolteService = recolteService;
        this.ressourceService = ressourceService;
        this.utilisateurService = utilisateurService;
        this.vergerService = vergerService;
        this.notificationService = notificationService;
        this.currentUserProvider = currentUserProvider;
        this.statistiqueAggregationService = statistiqueAggregationService;
    }

    /**
     * Planification d'une tournée : affecte récoltes validées + ressources disponibles
     * (vérifié par date, voir RessourceService.estDisponible — refus 409 sinon).
     * Transactionnel : écrit dans tournees, recoltes et notifications — si l'une de ces
     * écritures échoue (ex. ressource devenue indisponible entre-temps), tout est annulé.
     * Les règles de forme (date, présence d'une BENNE) sont vérifiées avant toute
     * écriture, pour ne pas envoyer de notification puis faire un rollback inutile.
     */
    @Transactional
    public Tournee planifier(String responsableCollecteId, PlanifierTourneeRequest request) {
        verifierDateNonPassee(request.dateTournee());
        List<String> ressourceIds = request.ressources() != null
                ? request.ressources().stream().map(AffectationRequest::ressourceId).toList()
                : List.of();
        Map<String, Ressource> ressourcesParId = ressourceService.findAllById(ressourceIds).stream()
                .collect(Collectors.toMap(Ressource::getId, Function.identity()));
        verifierAuMoinsUneBenne(ressourcesParId.values());

        Tournee tournee = new Tournee();
        tournee.setDateTournee(request.dateTournee());
        tournee.setResponsableCollecteId(responsableCollecteId);
        tournee.setChefEquipeId(request.chefEquipeId());
        tournee.setStatut(StatutTournee.PLANIFIEE);
        Tournee saved = tourneeRepository.save(tournee);

        String dateFormatee = DateTimeFormatter.ofPattern("dd/MM/yyyy")
                .withZone(FuseauMetier.ZONE)
                .format(request.dateTournee());
        List<Recolte> recoltesAffectees = request.recolteIds().stream()
                .map(recolteId -> recolteService.affecterATournee(recolteId, saved.getId()))
                .toList();
        Map<String, String> nomsVergers = nomsVergers(recoltesAffectees);
        recoltesAffectees.forEach(recolte -> notificationService.envoyer(
                recolte.getAgriculteurId(), "RECOLTE_PLANIFIEE",
                "Votre récolte du verger « " + nomsVergers.getOrDefault(recolte.getVergerId(), recolte.getVergerId())
                        + " » est planifiée le " + dateFormatee
        ));
        saved.setRecolteIds(request.recolteIds());

        if (request.ressources() != null) {
            LocalDate jourTournee = request.dateTournee().atZone(FuseauMetier.ZONE).toLocalDate();
            Set<String> ressourceIdsDejaAffectees = new HashSet<>();
            request.ressources().forEach(affectationRequest -> {
                Ressource ressource = ressourcesParId.get(affectationRequest.ressourceId());
                if (ressource == null) {
                    throw ResourceNotFoundException.of("Ressource", affectationRequest.ressourceId());
                }
                if (!ressourceIdsDejaAffectees.add(ressource.getId())) {
                    throw new BusinessRuleException("La ressource " + ressource.getLibelle()
                            + " est affectée plusieurs fois dans la même tournée");
                }
                if (!ressourceService.estDisponible(ressource.getId(), jourTournee)) {
                    throw new BusinessRuleException("La ressource " + ressource.getLibelle()
                            + " n'est pas disponible le " + dateFormatee);
                }
                saved.getRessourcesAffectees().add(new AffectationRessource(
                        ressource.getId(), ressource.getType(),
                        affectationRequest.creneauDebut(), affectationRequest.creneauFin()
                ));
            });
        }

        Tournee planifiee = tourneeRepository.save(saved);
        // Dans la transaction, comme les notifications aux agriculteurs : annulée si la planification échoue.
        notificationService.envoyer(planifiee.getChefEquipeId(), "TOURNEE_ASSIGNEE",
                "Nouvelle tournée le " + dateFormatee + " : " + resumeVergers(recoltesAffectees, nomsVergers) + ".");
        return planifiee;
    }

    /** « 3 vergers (Sioud, Zitouna, …) » : contenu lisible d'une tournée pour le chef d'équipe. */
    private static String resumeVergers(List<Recolte> recoltes, Map<String, String> nomsVergers) {
        List<String> noms = recoltes.stream()
                .map(r -> nomsVergers.getOrDefault(r.getVergerId(), r.getVergerId())).distinct().toList();
        String liste = noms.size() <= 3 ? String.join(", ", noms) : String.join(", ", noms.subList(0, 3)) + ", …";
        return noms.size() + " verger" + (noms.size() > 1 ? "s" : "") + " (" + liste + ")";
    }

    /** Règle métier : une tournée ne peut pas être planifiée dans le passé (jour calculé dans le fuseau Africa/Tunis). */
    private void verifierDateNonPassee(Instant dateTournee) {
        LocalDate jourTournee = dateTournee.atZone(FuseauMetier.ZONE).toLocalDate();
        if (jourTournee.isBefore(LocalDate.now(FuseauMetier.ZONE))) {
            throw new RequeteInvalideException("La date de la tournée ne peut pas être antérieure à aujourd'hui");
        }
    }

    /** Règle métier : une tournée ne peut démarrer qu'à partir de son jour prévu (fuseau Africa/Tunis), pas en avance. */
    private void verifierDateAtteinte(Tournee tournee) {
        LocalDate jourTournee = tournee.getDateTournee().atZone(FuseauMetier.ZONE).toLocalDate();
        if (jourTournee.isAfter(LocalDate.now(FuseauMetier.ZONE))) {
            throw new BusinessRuleException("Cette tournée est prévue le "
                    + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(jourTournee)
                    + ", elle ne peut pas démarrer avant cette date");
        }
    }

    /** Règle métier : le transport des olives jusqu'au pressoir nécessite au moins une benne. */
    private void verifierAuMoinsUneBenne(Collection<Ressource> ressources) {
        boolean auMoinsUneBenne = ressources.stream().anyMatch(r -> r.getType() == TypeRessource.BENNE);
        if (!auMoinsUneBenne) {
            throw new RequeteInvalideException("La tournée doit comporter au moins une ressource de type BENNE");
        }
    }

    /**
     * Modification d'une tournée encore PLANIFIEE : ajout / retrait de récoltes et de
     * ressources, changement de chef d'équipe. La requête porte la composition voulue ;
     * on en déduit les différences avec la composition actuelle.
     *
     * Pas de @Transactional (comme demarrer/terminer) : toutes les règles sont vérifiées
     * AVANT la première écriture (statut, récoltes ajoutées VALIDEE, ressources ajoutées
     * disponibles ce jour-là, au moins une BENNE). Une requête refusée ne modifie donc rien.
     */
    public Tournee modifier(String id, ModifierTourneeRequest request) {
        Tournee tournee = findById(id);
        if (tournee.getStatut() != StatutTournee.PLANIFIEE) {
            throw new BusinessRuleException("Seule une tournée PLANIFIEE peut être modifiée");
        }
        String ancienChefId = tournee.getChefEquipeId();
        LocalDate jourTournee = tournee.getDateTournee().atZone(FuseauMetier.ZONE).toLocalDate();
        String dateFormatee = FuseauMetier.formaterJour(tournee.getDateTournee());

        // --- 1. Vérifications, sans aucune écriture ---------------------------------
        Set<String> recoltesActuelles = new LinkedHashSet<>(tournee.getRecolteIds());
        Set<String> recoltesVoulues = new LinkedHashSet<>(request.recolteIds());
        List<String> recoltesAjoutees = recoltesVoulues.stream().filter(r -> !recoltesActuelles.contains(r)).toList();
        List<String> recoltesRetirees = recoltesActuelles.stream().filter(r -> !recoltesVoulues.contains(r)).toList();

        Map<String, Recolte> ajouteesParId = recolteService.findAllById(recoltesAjoutees).stream()
                .collect(Collectors.toMap(Recolte::getId, Function.identity()));
        for (String recolteId : recoltesAjoutees) {
            Recolte recolte = ajouteesParId.get(recolteId);
            if (recolte == null) {
                throw ResourceNotFoundException.of("Recolte", recolteId);
            }
            if (recolte.getStatut() != StatutRecolte.VALIDEE) {
                throw new BusinessRuleException("Seule une récolte VALIDEE peut être ajoutée à une tournée");
            }
        }

        List<AffectationRequest> affectationsVoulues = request.ressources() != null ? request.ressources() : List.of();
        Map<String, Ressource> ressourcesParId = ressourceService.findAllById(
                        affectationsVoulues.stream().map(AffectationRequest::ressourceId).toList()).stream()
                .collect(Collectors.toMap(Ressource::getId, Function.identity()));
        verifierAuMoinsUneBenne(ressourcesParId.values());
        Set<String> ressourcesActuelles = tournee.getRessourcesAffectees().stream()
                .map(AffectationRessource::getRessourceId).collect(Collectors.toSet());
        Set<String> dejaVues = new HashSet<>();
        List<AffectationRessource> nouvellesAffectations = new ArrayList<>();
        for (AffectationRequest affectation : affectationsVoulues) {
            Ressource ressource = ressourcesParId.get(affectation.ressourceId());
            if (ressource == null) {
                throw ResourceNotFoundException.of("Ressource", affectation.ressourceId());
            }
            if (!dejaVues.add(ressource.getId())) {
                throw new BusinessRuleException("La ressource " + ressource.getLibelle()
                        + " est affectée plusieurs fois dans la même tournée");
            }
            // Une ressource tombée en panne depuis la planification doit être remplacée :
            // garder la tournée telle quelle la rendrait inexécutable le jour venu.
            if (ressource.getStatut() != StatutRessource.DISPONIBLE) {
                throw new BusinessRuleException("La ressource " + ressource.getLibelle() + " est "
                        + (ressource.getStatut() == StatutRessource.MAINTENANCE ? "en maintenance" : "hors service")
                        + " : retirez-la et choisissez une ressource de remplacement");
            }
            // Une ressource déjà dans cette tournée la garde ; seule une ressource ajoutée est re-vérifiée.
            if (!ressourcesActuelles.contains(ressource.getId())
                    && !ressourceService.estDisponible(ressource.getId(), jourTournee)) {
                throw new BusinessRuleException("La ressource " + ressource.getLibelle()
                        + " n'est pas disponible le " + dateFormatee);
            }
            nouvellesAffectations.add(new AffectationRessource(ressource.getId(), ressource.getType(),
                    affectation.creneauDebut(), affectation.creneauFin()));
        }

        // --- 2. Écritures ----------------------------------------------------------
        List<Recolte> retirees = recoltesRetirees.stream().map(recolteService::retirerDeTournee).toList();
        List<Recolte> ajoutees = recoltesAjoutees.stream()
                .map(recolteId -> recolteService.affecterATournee(recolteId, tournee.getId()))
                .toList();
        tournee.setChefEquipeId(request.chefEquipeId());
        tournee.setRecolteIds(new ArrayList<>(recoltesVoulues));
        tournee.setRessourcesAffectees(nouvellesAffectations);
        Tournee sauvegardee = tourneeRepository.save(tournee);

        // --- 3. Notifications aux agriculteurs concernés ---------------------------
        List<Recolte> concernees = new ArrayList<>(retirees);
        concernees.addAll(ajoutees);
        Map<String, String> nomsVergers = nomsVergers(concernees);
        ajoutees.forEach(recolte -> notificationService.envoyer(recolte.getAgriculteurId(), "RECOLTE_PLANIFIEE",
                "Votre récolte du verger « " + nomsVergers.getOrDefault(recolte.getVergerId(), recolte.getVergerId())
                        + " » est planifiée le " + dateFormatee));
        retirees.forEach(recolte -> notificationService.envoyer(recolte.getAgriculteurId(), "RECOLTE_RETIREE",
                "Votre récolte du verger « " + nomsVergers.getOrDefault(recolte.getVergerId(), recolte.getVergerId())
                        + " » a été retirée de la tournée du " + dateFormatee
                        + ". Elle reste validée et sera replanifiée."));

        // --- 4. Chef d'équipe : nouveau chef, chef retiré, ou composition modifiée ----
        String nouveauChefId = sauvegardee.getChefEquipeId();
        if (!nouveauChefId.equals(ancienChefId)) {
            notificationService.envoyer(ancienChefId, "TOURNEE_ANNULEE",
                    "La tournée du " + dateFormatee + " a été confiée à un autre chef d'équipe.");
            List<Recolte> recoltesTournee = recolteService.findAllById(sauvegardee.getRecolteIds());
            notificationService.envoyer(nouveauChefId, "TOURNEE_ASSIGNEE", "Nouvelle tournée le " + dateFormatee
                    + " : " + resumeVergers(recoltesTournee, nomsVergers(recoltesTournee)) + ".");
        } else if (!ajoutees.isEmpty() || !retirees.isEmpty()) {
            notificationService.envoyer(nouveauChefId, "TOURNEE_MODIFIEE", "Votre tournée du " + dateFormatee
                    + " a été modifiée : " + ajoutees.size() + " verger(s) ajouté(s), "
                    + retirees.size() + " retiré(s).");
        }
        return sauvegardee;
    }

    /** Requête groupée ($in) : dates des tournées pour une liste d'ids, sans un appel par tournée. */
    public List<Tournee> findAllById(Collection<String> ids) {
        return StreamSupport.stream(tourneeRepository.findAllById(ids).spliterator(), false).toList();
    }

    /** Écran « Modifier la tournée » : une seule tournée, enrichie comme sur l'écran « Tournées ». */
    public TourneeDetailResponse findDetailById(String id) {
        return enrichir(List.of(findById(id))).get(0);
    }

    public Tournee findById(String id) {
        return tourneeRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Tournee", id));
    }

    /** Utilisé par l'endpoint exposé : applique le contrôle de propriété pour un CHEF_EQUIPE. */
    public Tournee findByIdVisible(String id) {
        Tournee tournee = findById(id);
        verifierAccesChefEquipe(tournee);
        return tournee;
    }

    /**
     * Écran « Tournées » (RESPONSABLE_COLLECTE, RESPONSABLE_LOGISTIQUE, ADMINISTRATEUR) :
     * filtre en base par statut et/ou plage de dates [du, au] (inclusive), puis enrichit
     * par requêtes groupées ($in/findAllById) — un aller-retour par collection annexe,
     * jamais un par tournée (pas de N+1).
     */
    public List<TourneeDetailResponse> findAllDetaille(StatutTournee statut, LocalDate du, LocalDate au) {
        List<Tournee> tournees = rechercherTournees(statut, du, au);
        return enrichir(tournees);
    }

    private List<Tournee> rechercherTournees(StatutTournee statut, LocalDate du, LocalDate au) {
        Instant debut = du != null ? du.atStartOfDay(FuseauMetier.ZONE).toInstant() : null;
        Instant fin = au != null ? au.plusDays(1).atStartOfDay(FuseauMetier.ZONE).toInstant() : null;

        if (statut != null && debut != null && fin != null) {
            return tourneeRepository.findByStatutAndDateTourneeBetween(statut, debut, fin);
        }
        if (statut != null) {
            return tourneeRepository.findByStatut(statut);
        }
        if (debut != null && fin != null) {
            return tourneeRepository.findByDateTourneeBetween(debut, fin);
        }
        return tourneeRepository.findAll();
    }

    private List<TourneeDetailResponse> enrichir(List<Tournee> tournees) {
        Set<String> recolteIds = tournees.stream()
                .flatMap(t -> t.getRecolteIds().stream())
                .collect(Collectors.toSet());
        Map<String, Recolte> recoltesParId = recolteService.findAllById(recolteIds).stream()
                .collect(Collectors.toMap(Recolte::getId, Function.identity()));

        Set<String> utilisateurIds = new HashSet<>();
        tournees.forEach(t -> utilisateurIds.add(t.getChefEquipeId()));
        recoltesParId.values().forEach(r -> utilisateurIds.add(r.getAgriculteurId()));
        Map<String, Utilisateur> utilisateursParId = utilisateurService.findAllById(utilisateurIds).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));

        Set<String> vergerIds = recoltesParId.values().stream().map(Recolte::getVergerId).collect(Collectors.toSet());
        Map<String, Verger> vergersParId = vergerService.findAllById(vergerIds).stream()
                .collect(Collectors.toMap(Verger::getId, Function.identity()));

        Set<String> ressourceIds = tournees.stream()
                .flatMap(t -> t.getRessourcesAffectees().stream())
                .map(AffectationRessource::getRessourceId)
                .collect(Collectors.toSet());
        Map<String, Ressource> ressourcesParId = ressourceService.findAllById(ressourceIds).stream()
                .collect(Collectors.toMap(Ressource::getId, Function.identity()));

        return tournees.stream()
                .map(t -> detailDe(t, utilisateursParId, recoltesParId, vergersParId, ressourcesParId))
                .toList();
    }

    private TourneeDetailResponse detailDe(Tournee tournee, Map<String, Utilisateur> utilisateursParId,
                                            Map<String, Recolte> recoltesParId, Map<String, Verger> vergersParId,
                                            Map<String, Ressource> ressourcesParId) {
        List<RecolteDetailDto> recoltes = tournee.getRecolteIds().stream()
                .map(id -> {
                    Recolte recolte = recoltesParId.get(id);
                    if (recolte == null) {
                        return new RecolteDetailDto(id, null, id, null, null, id, 0, null);
                    }
                    Verger verger = vergersParId.get(recolte.getVergerId());
                    String vergerNom = verger != null ? verger.getNom() : recolte.getVergerId();
                    GeoPointDto vergerLocalisation = verger != null ? GeoPointDto.from(verger.getLocalisation()) : null;
                    return new RecolteDetailDto(
                            id, recolte.getVergerId(), vergerNom, vergerLocalisation,
                            verger != null ? verger.getStatut() : null,
                            nomComplet(utilisateursParId, recolte.getAgriculteurId()),
                            recolte.getQuantiteEstimee(), recolte.getQuantiteRecoltee()
                    );
                })
                .toList();

        List<RessourceDetailDto> ressources = tournee.getRessourcesAffectees().stream()
                .map(affectation -> {
                    Ressource ressource = ressourcesParId.get(affectation.getRessourceId());
                    String libelle = ressource != null ? ressource.getLibelle() : affectation.getRessourceId();
                    return new RessourceDetailDto(affectation.getRessourceId(), affectation.getType(), libelle,
                            ressource != null ? ressource.getStatut() : null);
                })
                .toList();

        return new TourneeDetailResponse(
                tournee.getId(), tournee.getDateTournee(), tournee.getChefEquipeId(),
                nomComplet(utilisateursParId, tournee.getChefEquipeId()),
                tournee.getStatut(), recoltes, ressources, tournee.getAvancement(), tournee.getQuantiteTotaleRecoltee(),
                tournee.getDateDebut(), tournee.getDateFin()
        );
    }

    private String nomComplet(Map<String, Utilisateur> utilisateursParId, String id) {
        Utilisateur utilisateur = utilisateursParId.get(id);
        return utilisateur != null ? utilisateur.getPrenom() + " " + utilisateur.getNom() : id;
    }

    /**
     * Dropdown "Tournée" de l'écran Réceptions au pressoir (RESPONSABLE_PRESSOIR) : même
     * notion de statut recevable que ReceptionPressoirService.STATUTS_AUTORISES — tenue ici
     * séparément (domaine tournée, pas pressoir) ; si cette liste de statuts change un jour
     * côté pressoir, vérifier qu'elle doit aussi changer ici.
     */
    private static final Set<StatutTournee> STATUTS_RECEVABLES_PRESSOIR =
            Set.of(StatutTournee.EN_COURS, StatutTournee.TERMINEE);

    /**
     * Trois lectures groupées ($in), quel que soit le nombre de tournées : chefs d'équipe,
     * ressources affectées (libellés des bennes) et récoltes (poids attendu) — pas de N+1.
     */
    public List<TourneeRecevableResponse> findRecevables() {
        List<Tournee> tournees = tourneeRepository.findByStatutIn(STATUTS_RECEVABLES_PRESSOIR);
        Set<String> chefIds = tournees.stream().map(Tournee::getChefEquipeId).collect(Collectors.toSet());
        Map<String, Utilisateur> utilisateursParId = utilisateurService.findAllById(chefIds).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));

        Set<String> benneIds = tournees.stream()
                .flatMap(t -> t.getRessourcesAffectees().stream())
                .filter(a -> a.getType() == TypeRessource.BENNE)
                .map(AffectationRessource::getRessourceId)
                .collect(Collectors.toSet());
        Map<String, Ressource> bennesParId = ressourceService.findAllById(benneIds).stream()
                .collect(Collectors.toMap(Ressource::getId, Function.identity()));

        Set<String> recolteIds = tournees.stream()
                .flatMap(t -> t.getRecolteIds().stream())
                .collect(Collectors.toSet());
        Map<String, Recolte> recoltesParId = recolteService.findAllById(recolteIds).stream()
                .collect(Collectors.toMap(Recolte::getId, Function.identity()));

        return tournees.stream()
                .map(t -> TourneeRecevableResponse.from(t, nomComplet(utilisateursParId, t.getChefEquipeId()),
                        bennesDe(t, bennesParId), poidsAttendu(t, recoltesParId)))
                .toList();
    }

    private static List<TourneeRecevableResponse.BenneTournee> bennesDe(Tournee tournee,
                                                                        Map<String, Ressource> bennesParId) {
        return tournee.getRessourcesAffectees().stream()
                .filter(a -> a.getType() == TypeRessource.BENNE)
                .map(a -> {
                    Ressource benne = bennesParId.get(a.getRessourceId());
                    return new TourneeRecevableResponse.BenneTournee(a.getRessourceId(),
                            benne != null ? benne.getLibelle() : a.getRessourceId());
                })
                .toList();
    }

    private static double poidsAttendu(Tournee tournee, Map<String, Recolte> recoltesParId) {
        return tournee.getRecolteIds().stream()
                .map(recoltesParId::get)
                .filter(Objects::nonNull)
                .mapToDouble(r -> r.getQuantiteRecoltee() != null ? r.getQuantiteRecoltee() : r.getQuantiteEstimee())
                .sum();
    }

    public List<Tournee> findByChefEquipe(String chefEquipeId) {
        return tourneeRepository.findByChefEquipeId(chefEquipeId);
    }

    /** Écran « Mes tournées » (CHEF_EQUIPE) : même vue enrichie que l'écran « Tournées », filtrée sur le chef courant. */
    public List<TourneeDetailResponse> findByChefEquipeDetaille(String chefEquipeId) {
        return enrichir(findByChefEquipe(chefEquipeId));
    }

    /** Calendrier d'une ressource : tournées où elle est affectée, triées par date. */
    public List<Tournee> findByRessource(String ressourceId) {
        return tourneeRepository.findByRessourcesAffecteesRessourceIdOrderByDateTourneeAsc(ressourceId);
    }

    /**
     * Pas de @Transactional : les transactions MongoDB exigent un replica set, que
     * l'embedded Mongo des tests d'intégration (hors TourneePlanifierTransactionTest,
     * dédié) n'a pas. Contrairement à planifier(), il n'y a ici aucune règle métier
     * vérifiée après une première écriture (tout — propriété, statut — est contrôlé
     * avant la boucle ci-dessous) : pas de scénario de rollback à couvrir.
     */
    public Tournee demarrer(String id) {
        Tournee tournee = findById(id);
        verifierAccesChefEquipe(tournee);
        if (tournee.getStatut() != StatutTournee.PLANIFIEE) {
            throw new BusinessRuleException("Seule une tournée PLANIFIEE peut démarrer");
        }
        verifierDateAtteinte(tournee);
        tournee.setStatut(StatutTournee.EN_COURS);
        tournee.setDateDebut(Instant.now());
        List<Recolte> recoltes = tournee.getRecolteIds().stream().map(recolteService::demarrer).toList();
        recoltes.stream().map(Recolte::getVergerId).distinct()
                .forEach(vergerId -> vergerService.updateStatut(vergerId, StatutVerger.EN_COURS_RECOLTE));
        Tournee sauvegardee = tourneeRepository.save(tournee);

        Map<String, String> nomsVergers = nomsVergers(recoltes);
        recoltes.forEach(recolte -> notificationService.envoyer(recolte.getAgriculteurId(), "RECOLTE_EN_COURS",
                "L'équipe de récolte est arrivée : la récolte de votre verger « "
                        + nomsVergers.getOrDefault(recolte.getVergerId(), recolte.getVergerId()) + " » a commencé."));
        return sauvegardee;
    }

    public Tournee mettreAJourAvancement(String id, AvancementRequest request) {
        Tournee tournee = findById(id);
        verifierAccesChefEquipe(tournee);
        verifierNonCloturee(tournee);
        if (tournee.getStatut() != StatutTournee.EN_COURS) {
            throw new BusinessRuleException("La tournée doit être EN_COURS pour mettre à jour l'avancement");
        }
        if (request.quantites() != null) {
            verifierRecolteIdsDeLaTournee(tournee, request.quantites());
            request.quantites().forEach(q ->
                    recolteService.enregistrerQuantitePartielle(q.recolteId(), q.quantiteRecoltee()));
        }
        tournee.setAvancement(request.avancement());
        tournee.setQuantiteTotaleRecoltee(calculerQuantiteTotaleRecoltee(tournee));
        return tourneeRepository.save(tournee);
    }

    /** Jamais saisie par le client : somme des quantités déjà constatées sur chaque récolte de la tournée. */
    private double calculerQuantiteTotaleRecoltee(Tournee tournee) {
        return recolteService.findAllById(tournee.getRecolteIds()).stream()
                .mapToDouble(recolte -> recolte.getQuantiteRecoltee() != null ? recolte.getQuantiteRecoltee() : 0.0)
                .sum();
    }

    /**
     * Pas de @Transactional : même raisonnement que demarrer() ci-dessus — toutes les
     * vérifications (accès, statut, complétude des quantités, appartenance des
     * recolteId) ont lieu avant la première écriture. La tournée est volontairement
     * sauvegardée en dernier : si l'écriture d'une récolte échoue en cours de boucle,
     * la tournée reste EN_COURS et un rejeu de la même requête est possible — ce rejeu
     * est sans danger car RecolteService.terminer() réécrit simplement statut +
     * quantiteRecoltee, sans jamais lire-puis-vérifier l'état courant (une récolte déjà
     * TERMINEE avec la même quantité ne provoque pas d'erreur).
     */
    public Tournee terminer(String id, TerminerTourneeRequest request) {
        Tournee tournee = findById(id);
        verifierAccesChefEquipe(tournee);
        verifierNonCloturee(tournee);
        if (tournee.getStatut() != StatutTournee.EN_COURS) {
            throw new BusinessRuleException("Seule une tournée EN_COURS peut être terminée");
        }
        verifierRecolteIdsDeLaTournee(tournee, request.quantites());
        Map<String, Double> quantitesParRecolteId = request.quantites().stream()
                .collect(Collectors.toMap(QuantiteRecolteeDto::recolteId, QuantiteRecolteeDto::quantiteRecoltee));
        for (String recolteId : tournee.getRecolteIds()) {
            if (!quantitesParRecolteId.containsKey(recolteId)) {
                throw new RequeteInvalideException(
                        "La quantité récoltée est obligatoire pour chaque récolte de la tournée");
            }
        }

        Set<String> vergerIds = new HashSet<>();
        List<Recolte> recoltesTerminees = new ArrayList<>();
        double total = 0;
        for (String recolteId : tournee.getRecolteIds()) {
            double quantite = quantitesParRecolteId.get(recolteId);
            Recolte recolte = recolteService.terminer(recolteId, quantite);
            vergerIds.add(recolte.getVergerId());
            recoltesTerminees.add(recolte);
            total += quantite;
        }
        vergerIds.forEach(this::mettreAJourStatutVergerApresFinTournee);

        Map<String, String> nomsVergers = nomsVergers(recoltesTerminees);
        recoltesTerminees.forEach(recolte -> notificationService.envoyer(recolte.getAgriculteurId(), "RECOLTE_TERMINEE",
                "La récolte de votre verger « " + nomsVergers.getOrDefault(recolte.getVergerId(), recolte.getVergerId())
                        + " » est terminée : " + formaterKg(recolte.getQuantiteRecoltee()) + " récoltés."));

        tournee.setStatut(StatutTournee.TERMINEE);
        tournee.setDateFin(Instant.now());
        tournee.setAvancement(1.0);
        tournee.setQuantiteTotaleRecoltee(total);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        recalculerStatistiquesSansBloquer();
        return sauvegardee;
    }

    /**
     * Le recalcul du tableau de bord est un effet secondaire, pas une condition de
     * succès de la fin de tournée : une tournée déjà entièrement sauvegardée (récoltes
     * + verger + tournée) ne doit jamais être renvoyée en échec (500) à cause d'un
     * problème sur la vue pré-calculée — celle-ci sera de toute façon recalculée par le
     * job planifié (toutes les 30 min).
     */
    private void recalculerStatistiquesSansBloquer() {
        try {
            statistiqueAggregationService.recalculer();
        } catch (Exception e) {
            log.error("Échec du recalcul des statistiques après fin de tournée", e);
        }
    }

    /**
     * Un verger ne repasse en RECOLTE que si plus aucune de ses récoltes n'est active ;
     * s'il en reste une EN_COURS (autre tournée en train de le collecter), il reste/
     * repasse en EN_COURS_RECOLTE ; sinon (récoltes encore en attente mais aucune en
     * cours) il repasse en EN_ATTENTE.
     */
    private void mettreAJourStatutVergerApresFinTournee(String vergerId) {
        List<Recolte> actives = recolteService.findActivesParVerger(vergerId);
        StatutVerger nouveauStatut;
        if (actives.isEmpty()) {
            nouveauStatut = StatutVerger.RECOLTE;
        } else if (actives.stream().anyMatch(r -> r.getStatut() == StatutRecolte.EN_COURS)) {
            nouveauStatut = StatutVerger.EN_COURS_RECOLTE;
        } else {
            nouveauStatut = StatutVerger.EN_ATTENTE;
        }
        vergerService.updateStatut(vergerId, nouveauStatut);
    }

    /**
     * Statuts qu'un chef d'équipe peut constater sur le terrain. RECOLTE n'en fait pas
     * partie : il est posé par terminer(), qui vérifie qu'aucune autre récolte du verger
     * n'est encore active. EN_ATTENTE / MATURITE_OPTIMALE relèvent du suivi de maturité.
     */
    private static final Set<StatutVerger> STATUTS_VERGER_TERRAIN =
            Set.of(StatutVerger.EN_COURS_RECOLTE, StatutVerger.PROBLEME_SIGNALE);

    /**
     * Le chef d'équipe met à jour le statut d'un verger de SA tournée EN_COURS (ex. pluie,
     * accès impossible → PROBLEME_SIGNALE ; reprise → EN_COURS_RECOLTE). Moindre
     * privilège : il n'a plus accès à PATCH /api/vergers/{id}/statut, qui permettait de
     * modifier n'importe quel verger à n'importe quel moment.
     */
    public Verger mettreAJourStatutVerger(String tourneeId, String vergerId, StatutVerger statut, String motif) {
        Tournee tournee = findById(tourneeId);
        verifierAccesChefEquipe(tournee);
        verifierNonCloturee(tournee);
        if (tournee.getStatut() != StatutTournee.EN_COURS) {
            throw new BusinessRuleException("Le statut d'un verger se met à jour pendant la tournée (EN_COURS)");
        }
        if (!STATUTS_VERGER_TERRAIN.contains(statut)) {
            throw new RequeteInvalideException(
                    "Sur le terrain, un verger passe « en cours de récolte » ou « problème signalé » ; "
                            + "« récolté » est fixé automatiquement à la fin de la tournée");
        }
        List<Recolte> recoltesDuVerger = recolteService.findAllById(tournee.getRecolteIds()).stream()
                .filter(recolte -> vergerId.equals(recolte.getVergerId())).toList();
        if (recoltesDuVerger.isEmpty()) {
            throw new RequeteInvalideException("Ce verger ne fait pas partie de cette tournée");
        }
        String motifNettoye = motif != null && !motif.isBlank() ? motif.strip() : null;
        if (statut == StatutVerger.PROBLEME_SIGNALE && motifNettoye == null) {
            throw new RequeteInvalideException("Précisez le problème rencontré (pluie, accès impossible…)");
        }
        StatutVerger precedent = vergerService.findById(vergerId).getStatut();
        Verger verger = vergerService.updateStatut(vergerId, statut);
        notifierChangementTerrain(tournee, verger, precedent, motifNettoye, recoltesDuVerger);
        return verger;
    }

    /**
     * Problème signalé : la coopérative (tous les responsables de collecte, comme pour une
     * alerte terrain) doit réagir, et l'agriculteur apprend pourquoi sa récolte est
     * interrompue. Reprise après un problème : les responsables sont prévenus que c'est réglé.
     */
    private void notifierChangementTerrain(Tournee tournee, Verger verger, StatutVerger precedent, String motif,
                                           List<Recolte> recoltesDuVerger) {
        String chef = utilisateurService.findAllById(List.of(tournee.getChefEquipeId())).stream()
                .map(u -> u.getPrenom() + " " + u.getNom()).findFirst().orElse("Le chef d'équipe");
        if (verger.getStatut() == StatutVerger.PROBLEME_SIGNALE) {
            notificationService.notifierResponsablesCollecte("PROBLEME_TERRAIN", "Problème signalé par " + chef
                    + " sur le verger « " + verger.getNom() + " » (tournée du "
                    + FuseauMetier.formaterJour(tournee.getDateTournee()) + ") : " + motif);
            recoltesDuVerger.stream().map(Recolte::getAgriculteurId).distinct()
                    .forEach(agriculteurId -> notificationService.envoyer(agriculteurId, "PROBLEME_TERRAIN",
                            "La récolte de votre verger « " + verger.getNom() + " » est interrompue : " + motif
                                    + ". L'équipe reprendra dès que possible."));
        } else if (precedent == StatutVerger.PROBLEME_SIGNALE) {
            notificationService.notifierResponsablesCollecte("REPRISE_RECOLTE", chef
                    + " a repris la récolte du verger « " + verger.getNom() + " ».");
        }
    }

    /**
     * Une tournée TERMINEE est clôturée : avancement, quantités et statuts des vergers sont
     * figés (ce sont les chiffres transmis à l'agriculteur, au pressoir et au tableau de
     * bord). Message explicite plutôt que le générique « doit être EN_COURS ».
     */
    private static void verifierNonCloturee(Tournee tournee) {
        if (tournee.getStatut() == StatutTournee.TERMINEE) {
            String jour = tournee.getDateFin() != null ? FuseauMetier.formaterJour(tournee.getDateFin()) : "";
            throw new BusinessRuleException("Cette tournée a été clôturée" + (jour.isEmpty() ? "" : " le " + jour)
                    + " : plus aucune modification n'est possible");
        }
    }

    /** Anti-tampering : un chef ne doit pas pouvoir renseigner la quantité d'une récolte hors de sa tournée. */
    private void verifierRecolteIdsDeLaTournee(Tournee tournee, List<QuantiteRecolteeDto> quantites) {
        Set<String> recolteIdsValides = new HashSet<>(tournee.getRecolteIds());
        for (QuantiteRecolteeDto q : quantites) {
            if (!recolteIdsValides.contains(q.recolteId())) {
                throw new RequeteInvalideException(
                        "La récolte " + q.recolteId() + " ne fait pas partie de cette tournée");
            }
        }
    }

    public Tournee annuler(String id) {
        Tournee tournee = findById(id);
        if (tournee.getStatut() != StatutTournee.PLANIFIEE) {
            throw new BusinessRuleException("Seule une tournée PLANIFIEE peut être annulée");
        }
        tournee.setStatut(StatutTournee.ANNULEE);
        List<Recolte> recoltes = tournee.getRecolteIds().stream().map(recolteService::retirerDeTournee).toList();
        Tournee sauvegardee = tourneeRepository.save(tournee);

        String jour = FuseauMetier.formaterJour(tournee.getDateTournee());
        Map<String, String> nomsVergers = nomsVergers(recoltes);
        recoltes.forEach(recolte -> notificationService.envoyer(recolte.getAgriculteurId(), "TOURNEE_ANNULEE",
                "La tournée du " + jour + " prévue sur votre verger « "
                        + nomsVergers.getOrDefault(recolte.getVergerId(), recolte.getVergerId())
                        + " » a été annulée. Votre récolte reste validée et sera replanifiée."));
        notificationService.envoyer(tournee.getChefEquipeId(), "TOURNEE_ANNULEE",
                "Votre tournée du " + jour + " a été annulée par le responsable de collecte.");
        return sauvegardee;
    }

    /** Nom des vergers des récoltes, en une seule requête groupée ($in) — pas une par récolte. */
    private Map<String, String> nomsVergers(Collection<Recolte> recoltes) {
        Set<String> vergerIds = recoltes.stream().map(Recolte::getVergerId).collect(Collectors.toSet());
        return vergerService.findAllById(vergerIds).stream().collect(Collectors.toMap(Verger::getId, Verger::getNom));
    }

    private static String formaterKg(Double quantite) {
        double q = quantite != null ? quantite : 0;
        return (q == Math.rint(q) ? String.valueOf((long) q) : String.valueOf(q)) + " kg";
    }

    /** Une récolte planifiée a été annulée par l'agriculteur : elle quitte sa tournée (voir RecolteAnnuleeEvent). */
    @EventListener
    public void surRecolteAnnulee(RecolteAnnuleeEvent evenement) {
        tourneeRepository.retirerRecolte(evenement.tourneeId(), evenement.recolteId());
    }

    /** Un CHEF_EQUIPE ne peut agir que sur une tournée dont il est le chef ; les autres rôles ne sont pas restreints. */
    private void verifierAccesChefEquipe(Tournee tournee) {
        CurrentUser currentUser = currentUserProvider.get();
        if (currentUser.role() == RoleUtilisateur.CHEF_EQUIPE
                && !tournee.getChefEquipeId().equals(currentUser.id())) {
            throw new AccessDeniedBusinessException("Cette tournée n'est pas affectée à ce chef d'équipe");
        }
    }
}
