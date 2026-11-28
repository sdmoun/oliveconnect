package com.oliveconnect.recolte.service;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.recolte.dto.CreateRecolteRequest;
import com.oliveconnect.recolte.dto.UpdateRecolteRequest;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Service
public class RecolteService {

    private static final Set<StatutRecolte> MODIFIABLE = Set.of(
            StatutRecolte.DEMANDEE, StatutRecolte.VALIDEE, StatutRecolte.PLANIFIEE
    );

    private final RecolteRepository recolteRepository;

    public RecolteService(RecolteRepository recolteRepository) {
        this.recolteRepository = recolteRepository;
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

    public List<Recolte> findAll() {
        return recolteRepository.findAll();
    }

    public List<Recolte> findByAgriculteur(String agriculteurId) {
        return recolteRepository.findByAgriculteurId(agriculteurId);
    }

    public List<Recolte> findByStatut(StatutRecolte statut) {
        return recolteRepository.findByStatutOrderByDateSouhaiteeAsc(statut);
    }

    public List<Recolte> findByTournee(String tourneeId) {
        return recolteRepository.findByTourneeId(tourneeId);
    }

    public Recolte modifier(String id, String agriculteurId, UpdateRecolteRequest request) {
        Recolte recolte = findById(id);
        verifierProprietaire(recolte, agriculteurId);
        verifierModifiable(recolte);
        recolte.setDateSouhaitee(request.dateSouhaitee());
        recolte.setQuantiteEstimee(request.quantiteEstimee());
        recolte.setCommentaire(request.commentaire());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    public Recolte annuler(String id, String agriculteurId) {
        Recolte recolte = findById(id);
        verifierProprietaire(recolte, agriculteurId);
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

    public Recolte terminer(String id, double quantiteRecoltee) {
        Recolte recolte = findById(id);
        recolte.setStatut(StatutRecolte.TERMINEE);
        recolte.setQuantiteRecoltee(quantiteRecoltee);
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private void verifierProprietaire(Recolte recolte, String agriculteurId) {
        if (!recolte.getAgriculteurId().equals(agriculteurId)) {
            throw new BusinessRuleException("Cette récolte n'appartient pas à cet agriculteur");
        }
    }

    private void verifierModifiable(Recolte recolte) {
        if (!MODIFIABLE.contains(recolte.getStatut())) {
            throw new BusinessRuleException(
                    "La récolte ne peut plus être modifiée/annulée une fois la tournée démarrée");
        }
    }
}
