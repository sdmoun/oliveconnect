package com.oliveconnect.ressource.service;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.ressource.dto.CreateRessourceRequest;
import com.oliveconnect.ressource.dto.ReserverCreneauRequest;
import com.oliveconnect.ressource.entity.CreneauDisponibilite;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class RessourceService {

    private final RessourceRepository ressourceRepository;

    public RessourceService(RessourceRepository ressourceRepository) {
        this.ressourceRepository = ressourceRepository;
    }

    public Ressource create(CreateRessourceRequest request) {
        Ressource ressource = new Ressource();
        ressource.setType(request.type());
        ressource.setLibelle(request.libelle());
        ressource.setResponsableLogistiqueId(request.responsableLogistiqueId());
        ressource.setStatut(StatutRessource.DISPONIBLE);
        if (request.attributsSpecifiques() != null) {
            ressource.setAttributsSpecifiques(request.attributsSpecifiques());
        }
        return ressourceRepository.save(ressource);
    }

    public Ressource findById(String id) {
        return ressourceRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Ressource", id));
    }

    public List<Ressource> findAll() {
        return ressourceRepository.findAll();
    }

    public List<Ressource> findByType(TypeRessource type) {
        return ressourceRepository.findByType(type);
    }

    public List<Ressource> findDisponibles(TypeRessource type) {
        return type != null
                ? ressourceRepository.findByTypeAndStatut(type, StatutRessource.DISPONIBLE)
                : ressourceRepository.findByStatut(StatutRessource.DISPONIBLE);
    }

    public Ressource changerStatut(String id, StatutRessource statut) {
        Ressource ressource = findById(id);
        ressource.setStatut(statut);
        return ressourceRepository.save(ressource);
    }

    /** Réservation atomique pour une tournée (affectation, règle R2/R6). */
    public Ressource reserver(String id, ReserverCreneauRequest request) {
        Ressource ressource = findById(id);
        if (ressource.getStatut() != StatutRessource.DISPONIBLE) {
            throw new BusinessRuleException("Ressource non disponible: " + id);
        }
        CreneauDisponibilite creneau = new CreneauDisponibilite(
                UUID.randomUUID().toString(), request.debut(), request.fin(), "RESERVE", request.tourneeId()
        );
        ressource.getDisponibilites().add(creneau);
        ressource.setStatut(StatutRessource.AFFECTE);
        return ressourceRepository.save(ressource);
    }

    public Ressource liberer(String id) {
        Ressource ressource = findById(id);
        ressource.setStatut(StatutRessource.DISPONIBLE);
        return ressourceRepository.save(ressource);
    }
}
