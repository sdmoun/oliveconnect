package com.oliveconnect.pressoir.service;

import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.pressoir.dto.CreatePressoirRequest;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PressoirService {

    private final PressoirRepository pressoirRepository;
    private final MongoTemplate mongoTemplate;

    public PressoirService(PressoirRepository pressoirRepository, MongoTemplate mongoTemplate) {
        this.pressoirRepository = pressoirRepository;
        this.mongoTemplate = mongoTemplate;
    }

    public Pressoir create(CreatePressoirRequest request) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom(request.nom());
        pressoir.setLocalisation(request.localisation().toGeoJsonPoint());
        pressoir.setCapaciteTotale(request.capaciteTotale());
        pressoir.setCapaciteDisponible(request.capaciteTotale());
        pressoir.setResponsablePressoirId(request.responsablePressoirId());
        return pressoirRepository.save(pressoir);
    }

    public Pressoir findById(String id) {
        return pressoirRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Pressoir", id));
    }

    public List<Pressoir> findAll() {
        return pressoirRepository.findAll();
    }

    /**
     * Décrémente atomiquement la capacité disponible (règle de l'API de
     * persistance : $inc plutôt qu'un cycle lecture-modification-écriture).
     */
    public void decrementerCapacite(String pressoirId, double poids) {
        Pressoir pressoir = findById(pressoirId);
        if (pressoir.getCapaciteDisponible() < poids) {
            throw new BusinessRuleException(
                    "Capacité restante dépassée au pressoir " + pressoir.getNom() + " : "
                            + pressoir.getCapaciteDisponible() + " kg disponibles, " + poids + " kg demandés");
        }
        Query query = Query.query(Criteria.where("_id").is(pressoirId));
        Update update = new Update().inc("capaciteDisponible", -poids);
        mongoTemplate.updateFirst(query, update, Pressoir.class);
    }

    public Pressoir reinitialiserCapacite(String id) {
        Pressoir pressoir = findById(id);
        pressoir.setCapaciteDisponible(pressoir.getCapaciteTotale());
        return pressoirRepository.save(pressoir);
    }
}
