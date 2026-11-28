package com.oliveconnect.ressource.service;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.ressource.dto.CreateRessourceRequest;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import org.springframework.stereotype.Service;

import java.util.List;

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

    /**
     * Réservation pour une tournée (règle R2/R6) : méthode interne, appelée uniquement par
     * TourneeService.planifier. Le créneau lui-même (dates, tourneeId) est porté par
     * tournees.ressourcesAffectees, seule source de vérité du calendrier — ici on ne fait
     * que la transition de statut, pour éviter de dupliquer la même donnée de planification
     * dans deux collections (diapo 17 : « chaque copie a un prix »).
     */
    public Ressource reserver(String id) {
        Ressource ressource = findById(id);
        if (ressource.getStatut() != StatutRessource.DISPONIBLE) {
            throw new BusinessRuleException("Ressource non disponible: " + id);
        }
        ressource.setStatut(StatutRessource.AFFECTE);
        return ressourceRepository.save(ressource);
    }

    public Ressource liberer(String id) {
        Ressource ressource = findById(id);
        ressource.setStatut(StatutRessource.DISPONIBLE);
        return ressourceRepository.save(ressource);
    }
}
