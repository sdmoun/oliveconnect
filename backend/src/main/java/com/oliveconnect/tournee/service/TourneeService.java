package com.oliveconnect.tournee.service;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.notification.service.NotificationService;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.service.RecolteService;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.service.RessourceService;
import com.oliveconnect.tournee.dto.AvancementRequest;
import com.oliveconnect.tournee.dto.PlanifierTourneeRequest;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class TourneeService {

    private final TourneeRepository tourneeRepository;
    private final RecolteService recolteService;
    private final RessourceService ressourceService;
    private final NotificationService notificationService;

    public TourneeService(TourneeRepository tourneeRepository,
                           RecolteService recolteService,
                           RessourceService ressourceService,
                           NotificationService notificationService) {
        this.tourneeRepository = tourneeRepository;
        this.recolteService = recolteService;
        this.ressourceService = ressourceService;
        this.notificationService = notificationService;
    }

    /**
     * Planification d'une tournée : affecte récoltes validées + ressources disponibles
     * (vérifié par date, voir RessourceService.estDisponible — refus 409 sinon).
     * Transactionnel : écrit dans tournees, recoltes et notifications — si l'une de ces
     * écritures échoue (ex. ressource devenue indisponible entre-temps), tout est annulé.
     */
    @Transactional
    public Tournee planifier(String responsableCollecteId, PlanifierTourneeRequest request) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(request.dateTournee());
        tournee.setResponsableCollecteId(responsableCollecteId);
        tournee.setChefEquipeId(request.chefEquipeId());
        tournee.setStatut(StatutTournee.PLANIFIEE);
        Tournee saved = tourneeRepository.save(tournee);

        String dateFormatee = DateTimeFormatter.ofPattern("dd/MM/yyyy")
                .withZone(FuseauMetier.ZONE)
                .format(request.dateTournee());
        request.recolteIds().forEach(recolteId -> {
            Recolte recolte = recolteService.affecterATournee(recolteId, saved.getId());
            notificationService.envoyer(
                    recolte.getAgriculteurId(), "RECOLTE_PLANIFIEE",
                    "Votre récolte du verger " + recolte.getVergerId() + " est planifiée le " + dateFormatee
            );
        });
        saved.setRecolteIds(request.recolteIds());

        if (request.ressources() != null) {
            LocalDate jourTournee = request.dateTournee().atZone(FuseauMetier.ZONE).toLocalDate();
            Set<String> ressourceIdsDejaAffectees = new HashSet<>();
            request.ressources().forEach(affectationRequest -> {
                Ressource ressource = ressourceService.findById(affectationRequest.ressourceId());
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

        return tourneeRepository.save(saved);
    }

    public Tournee findById(String id) {
        return tourneeRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Tournee", id));
    }

    public List<Tournee> findAll() {
        return tourneeRepository.findAll();
    }

    public List<Tournee> findByStatut(StatutTournee statut) {
        return tourneeRepository.findByStatut(statut);
    }

    public List<Tournee> findByChefEquipe(String chefEquipeId) {
        return tourneeRepository.findByChefEquipeId(chefEquipeId);
    }

    /** Calendrier d'une ressource : tournées où elle est affectée, triées par date. */
    public List<Tournee> findByRessource(String ressourceId) {
        return tourneeRepository.findByRessourcesAffecteesRessourceIdOrderByDateTourneeAsc(ressourceId);
    }

    public Tournee demarrer(String id) {
        Tournee tournee = findById(id);
        if (tournee.getStatut() != StatutTournee.PLANIFIEE) {
            throw new BusinessRuleException("Seule une tournée PLANIFIEE peut démarrer");
        }
        tournee.setStatut(StatutTournee.EN_COURS);
        tournee.setDateDebut(Instant.now());
        tournee.getRecolteIds().forEach(recolteService::demarrer);
        return tourneeRepository.save(tournee);
    }

    public Tournee mettreAJourAvancement(String id, AvancementRequest request) {
        Tournee tournee = findById(id);
        if (tournee.getStatut() != StatutTournee.EN_COURS) {
            throw new BusinessRuleException("La tournée doit être EN_COURS pour mettre à jour l'avancement");
        }
        tournee.setAvancement(request.avancement());
        tournee.setQuantiteTotaleRecoltee(request.quantiteTotaleRecoltee());
        return tourneeRepository.save(tournee);
    }

    public Tournee terminer(String id) {
        Tournee tournee = findById(id);
        tournee.setStatut(StatutTournee.TERMINEE);
        tournee.setDateFin(Instant.now());
        tournee.setAvancement(1.0);
        return tourneeRepository.save(tournee);
    }

    public Tournee annuler(String id) {
        Tournee tournee = findById(id);
        if (tournee.getStatut() == StatutTournee.TERMINEE) {
            throw new BusinessRuleException("Une tournée terminée ne peut pas être annulée");
        }
        tournee.setStatut(StatutTournee.ANNULEE);
        tournee.getRecolteIds().forEach(recolteService::retirerDeTournee);
        return tourneeRepository.save(tournee);
    }
}
