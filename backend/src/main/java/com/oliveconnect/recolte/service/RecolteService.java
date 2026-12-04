package com.oliveconnect.recolte.service;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.exception.AccessDeniedBusinessException;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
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

    public RecolteService(RecolteRepository recolteRepository, CurrentUserProvider currentUserProvider,
                           VergerService vergerService, UtilisateurService utilisateurService,
                           DonneeExterneQueryService donneeExterneQueryService) {
        this.recolteRepository = recolteRepository;
        this.currentUserProvider = currentUserProvider;
        this.vergerService = vergerService;
        this.utilisateurService = utilisateurService;
        this.donneeExterneQueryService = donneeExterneQueryService;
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
        return recolteRepository.save(recolte);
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
        recolte.setStatut(StatutRecolte.ANNULEE);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    public Recolte valider(String id) {
        Recolte recolte = findById(id);
        if (recolte.getStatut() != StatutRecolte.DEMANDEE) {
            throw new BusinessRuleException("Seule une récolte DEMANDEE peut être validée");
        }
        recolte.setStatut(StatutRecolte.VALIDEE);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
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
