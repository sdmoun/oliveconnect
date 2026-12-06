package com.oliveconnect.recolte.service;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.common.exception.AccessDeniedBusinessException;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.notification.service.NotificationService;
import com.oliveconnect.donneeexterne.service.DonneeExterneQueryService;
import com.oliveconnect.recolte.dto.CreateRecolteRequest;
import com.oliveconnect.recolte.dto.RecolteDetailResponse;
import com.oliveconnect.recolte.dto.UpdateRecolteRequest;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.security.CurrentUser;
import com.oliveconnect.security.CurrentUserProvider;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Service
public class RecolteService {

    private static final Set<StatutRecolte> MODIFIABLE = Set.of(
            StatutRecolte.DEMANDEE, StatutRecolte.VALIDEE, StatutRecolte.PLANIFIEE
    );

    /** Statuts pour lesquels une récolte est encore « en vie » (ni terminée, ni annulée). */
    private static final Set<StatutRecolte> ACTIFS = Set.of(
            StatutRecolte.DEMANDEE, StatutRecolte.VALIDEE, StatutRecolte.PLANIFIEE, StatutRecolte.EN_COURS
    );

    private final RecolteRepository recolteRepository;
    private final CurrentUserProvider currentUserProvider;
    private final VergerService vergerService;
    private final UtilisateurService utilisateurService;
    private final DonneeExterneQueryService donneeExterneQueryService;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher evenements;

    public RecolteService(RecolteRepository recolteRepository, CurrentUserProvider currentUserProvider,
                           VergerService vergerService, UtilisateurService utilisateurService,
                           DonneeExterneQueryService donneeExterneQueryService,
                           NotificationService notificationService, ApplicationEventPublisher evenements) {
        this.recolteRepository = recolteRepository;
        this.currentUserProvider = currentUserProvider;
        this.vergerService = vergerService;
        this.utilisateurService = utilisateurService;
        this.donneeExterneQueryService = donneeExterneQueryService;
        this.notificationService = notificationService;
        this.evenements = evenements;
    }

    public Recolte declarer(String agriculteurId, CreateRecolteRequest request) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(request.vergerId());
        recolte.setAgriculteurId(agriculteurId);
        recolte.setType(request.type());
        recolte.setStatut(StatutRecolte.DEMANDEE);
        recolte.setDateSouhaitee(request.dateSouhaitee());
        recolte.setQuantiteEstimee(request.quantiteEstimee());
        recolte.setCommentaire(request.commentaire());
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        Recolte saved = recolteRepository.save(recolte);

        // L'agriculteur, lui, reçoit un message éphémère à l'écran (pas de notification stockée).
        notificationService.notifierResponsablesCollecte("RECOLTE_DECLAREE",
                "Nouvelle demande de récolte " + (saved.getType() == TypeRecolte.URGENTE ? "URGENTE" : "planifiée")
                        + " de " + nomAgriculteur(saved) + " sur le verger « " + nomVerger(saved) + " », souhaitée le "
                        + FuseauMetier.formaterJour(saved.getDateSouhaitee())
                        + " (" + formaterKg(saved.getQuantiteEstimee()) + " estimés).");
        return saved;
    }

    private String nomVerger(Recolte recolte) {
        return vergerService.findById(recolte.getVergerId()).getNom();
    }

    private String nomAgriculteur(Recolte recolte) {
        Utilisateur agriculteur = utilisateurService.findById(recolte.getAgriculteurId());
        return agriculteur.getPrenom() + " " + agriculteur.getNom();
    }

    private static String formaterKg(double quantite) {
        return (quantite == Math.rint(quantite) ? String.valueOf((long) quantite) : String.valueOf(quantite)) + " kg";
    }

    public Recolte findById(String id) {
        return recolteRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Recolte", id));
    }

    /** Utilisé par l'endpoint exposé : applique le contrôle de propriété pour un AGRICULTEUR. */
    public Recolte findByIdVisible(String id) {
        Recolte recolte = findById(id);
        verifierProprietaireSiAgriculteur(recolte);
        return recolte;
    }

    public List<Recolte> findAll() {
        return recolteRepository.findAll();
    }

    public List<Recolte> findByAgriculteur(String agriculteurId) {
        return recolteRepository.findByAgriculteurId(agriculteurId);
    }

    public List<Recolte> findByStatut(StatutRecolte statut) {
        return recolteRepository.findByStatutOrderByDateSouhaiteeAsc(statut);
    }

    /**
     * Écrans internes (file de validation, planifier une tournée) : vue enrichie
     * (verger + agriculteur résolus), par requêtes groupées ($in) — pas de N+1.
     */
    public List<RecolteDetailResponse> findAllDetaille(StatutRecolte statut) {
        List<Recolte> recoltes = statut != null ? findByStatut(statut) : findAll();
        return enrichir(recoltes);
    }

    private List<RecolteDetailResponse> enrichir(List<Recolte> recoltes) {
        Set<String> vergerIds = recoltes.stream().map(Recolte::getVergerId).collect(Collectors.toSet());
        Map<String, Verger> vergersParId = vergerService.findAllById(vergerIds).stream()
                .collect(Collectors.toMap(Verger::getId, Function.identity()));

        Set<String> agriculteurIds = recoltes.stream().map(Recolte::getAgriculteurId).collect(Collectors.toSet());
        Map<String, Utilisateur> utilisateursParId = utilisateurService.findAllById(agriculteurIds).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));

        // Une seule requête pour toute la liste (vergerId IN ...), pas une par récolte.
        Set<String> vergersAvecPluie = donneeExterneQueryService.vergersAvecPluieDernieres24h(vergerIds);

        return recoltes.stream().map(r -> {
            Verger verger = vergersParId.get(r.getVergerId());
            Utilisateur agriculteur = utilisateursParId.get(r.getAgriculteurId());
            String vergerNom = verger != null ? verger.getNom() : r.getVergerId();
            String agriculteurNom = agriculteur != null
                    ? agriculteur.getPrenom() + " " + agriculteur.getNom() : r.getAgriculteurId();
            boolean pluieRecente24h = vergersAvecPluie.contains(r.getVergerId());
            return new RecolteDetailResponse(
                    r.getId(), vergerNom, agriculteurNom, r.getType(), r.getStatut(), r.getDateSouhaitee(),
                    r.getQuantiteEstimee(), r.getQuantiteRecoltee(), r.getTourneeId(), r.getCommentaire(),
                    r.getDateCreation(), r.getDateModification(), pluieRecente24h
            );
        }).toList();
    }

    /** Requête groupée ($in) : utilisée pour enrichir une liste sans un appel par élément (pas de N+1). */
    public List<Recolte> findAllById(Collection<String> ids) {
        return StreamSupport.stream(recolteRepository.findAllById(ids).spliterator(), false).toList();
    }

    public Recolte modifier(String id, UpdateRecolteRequest request) {
        Recolte recolte = findById(id);
        verifierProprietaireSiAgriculteur(recolte);
        verifierModifiable(recolte);
        recolte.setDateSouhaitee(request.dateSouhaitee());
        recolte.setQuantiteEstimee(request.quantiteEstimee());
        recolte.setCommentaire(request.commentaire());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    public Recolte annuler(String id) {
        Recolte recolte = findById(id);
        verifierProprietaireSiAgriculteur(recolte);
        verifierModifiable(recolte);
        StatutRecolte statutPrecedent = recolte.getStatut();

        // Référence dans les deux sens (tournees.recolteIds ↔ recoltes.tourneeId) : les
        // deux côtés sont défaits, sinon le démarrage de la tournée ferait « revivre »
        // la récolte annulée. Le retrait côté tournée passe AVANT l'écriture de la
        // récolte : si celle-ci échouait ensuite, la récolte resterait simplement
        // PLANIFIEE et l'annulation pourrait être rejouée ($pull est idempotent) ; dans
        // l'ordre inverse, une récolte ANNULEE resterait listée dans la tournée.
        if (recolte.getTourneeId() != null) {
            evenements.publishEvent(new RecolteAnnuleeEvent(recolte.getId(), recolte.getTourneeId()));
            recolte.setTourneeId(null);
        }
        recolte.setStatut(StatutRecolte.ANNULEE);
        recolte.setDateModification(Instant.now());
        Recolte saved = recolteRepository.save(recolte);

        String precision = switch (statutPrecedent) {
            case PLANIFIEE -> " Elle a été retirée de la tournée où elle était planifiée.";
            case VALIDEE -> " Elle avait déjà été validée.";
            default -> "";
        };
        notificationService.notifierResponsablesCollecte("RECOLTE_ANNULEE",
                nomAgriculteur(saved) + " a annulé sa récolte sur le verger « " + nomVerger(saved)
                        + " » prévue le " + FuseauMetier.formaterJour(saved.getDateSouhaitee()) + "." + precision);
        return saved;
    }

    public Recolte valider(String id) {
        Recolte recolte = findById(id);
        if (recolte.getStatut() != StatutRecolte.DEMANDEE) {
            throw new BusinessRuleException("Seule une récolte DEMANDEE peut être validée");
        }
        recolte.setStatut(StatutRecolte.VALIDEE);
        recolte.setDateModification(Instant.now());
        Recolte saved = recolteRepository.save(recolte);

        notificationService.envoyer(saved.getAgriculteurId(), "RECOLTE_VALIDEE",
                "Votre demande de récolte sur le verger « " + nomVerger(saved) + " » (souhaitée le "
                        + FuseauMetier.formaterJour(saved.getDateSouhaitee())
                        + ") a été validée par la coopérative. Elle sera bientôt planifiée dans une tournée.");
        return saved;
    }

    /** Appelé par TourneeService lors de la planification d'une tournée. */
    public Recolte affecterATournee(String id, String tourneeId) {
        Recolte recolte = findById(id);
        if (recolte.getStatut() != StatutRecolte.VALIDEE) {
            throw new BusinessRuleException("Seule une récolte VALIDEE peut être planifiée dans une tournée");
        }
        recolte.setTourneeId(tourneeId);
        recolte.setStatut(StatutRecolte.PLANIFIEE);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    /** Appelé par TourneeService lors du démarrage d'une tournée (pas d'endpoint direct : démarrer une récolte seule hors tournée n'a pas de sens métier). */
    public Recolte demarrer(String id) {
        Recolte recolte = findById(id);
        // Garde-fou : seule une récolte planifiée démarre (jamais une ANNULEE ou TERMINEE).
        if (recolte.getStatut() != StatutRecolte.PLANIFIEE) {
            throw new BusinessRuleException("La récolte " + id + " ne peut pas démarrer : son statut est "
                    + recolte.getStatut() + " (PLANIFIEE attendu)");
        }
        recolte.setStatut(StatutRecolte.EN_COURS);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    /** Appelé par TourneeService lors de l'annulation d'une tournée. */
    public Recolte retirerDeTournee(String id) {
        Recolte recolte = findById(id);
        recolte.setTourneeId(null);
        recolte.setStatut(StatutRecolte.VALIDEE);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    /**
     * Appelé par TourneeService.terminer (pas d'endpoint direct : terminer une récolte
     * seule hors tournée n'a pas de sens métier). Volontairement idempotent : ne
     * compare pas au statut courant avant d'écrire, pour pouvoir être rejoué sans
     * erreur sur une récolte déjà TERMINEE avec la même quantité (cf. TourneeService.terminer).
     */
    public Recolte terminer(String id, double quantiteRecoltee) {
        Recolte recolte = findById(id);
        recolte.setStatut(StatutRecolte.TERMINEE);
        recolte.setQuantiteRecoltee(quantiteRecoltee);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    /** Saisie progressive en cours de tournée : ne change pas le statut, juste la quantité constatée à ce stade. */
    public Recolte enregistrerQuantitePartielle(String id, double quantiteRecoltee) {
        Recolte recolte = findById(id);
        recolte.setQuantiteRecoltee(quantiteRecoltee);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    /** Appelé par TourneeService.terminer pour décider du nouveau statut du verger. */
    public List<Recolte> findActivesParVerger(String vergerId) {
        return recolteRepository.findByVergerIdAndStatutIn(vergerId, ACTIFS);
    }

    /**
     * Appelé par AlerteVergerController : une alerte MATURITE_OPTIMALE propose au
     * responsable de collecte de valider directement les récoltes encore en attente
     * de ce verger (DEMANDEE — pas VALIDEE/PLANIFIEE, déjà traitées).
     */
    /** Récoltes ni terminées, ni annulées, ni en cours (DEMANDEE, VALIDEE, PLANIFIEE) de ces vergers. */
    public List<Recolte> findActivesParVergers(Collection<String> vergerIds) {
        return recolteRepository.findByStatutInAndVergerIdIn(
                Set.of(StatutRecolte.DEMANDEE, StatutRecolte.VALIDEE, StatutRecolte.PLANIFIEE), vergerIds);
    }

    public List<Recolte> findEnAttenteParVerger(String vergerId) {
        return recolteRepository.findByVergerIdAndStatutIn(vergerId, Set.of(StatutRecolte.DEMANDEE));
    }

    private void verifierProprietaireSiAgriculteur(Recolte recolte) {
        CurrentUser currentUser = currentUserProvider.get();
        if (currentUser.isAgriculteur() && !recolte.getAgriculteurId().equals(currentUser.id())) {
            throw new AccessDeniedBusinessException("Cette récolte n'appartient pas à l'utilisateur courant");
        }
    }

    private void verifierModifiable(Recolte recolte) {
        if (!MODIFIABLE.contains(recolte.getStatut())) {
            throw new BusinessRuleException(
                    "La récolte ne peut plus être modifiée/annulée une fois la tournée démarrée");
        }
    }
}
