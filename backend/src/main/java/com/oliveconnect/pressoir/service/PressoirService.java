package com.oliveconnect.pressoir.service;

import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.pressoir.dto.CreatePressoirRequest;
import com.oliveconnect.pressoir.dto.PressoirResponse;
import com.oliveconnect.pressoir.entity.ChargePressoir;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.ChargePressoirRepository;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class PressoirService {

    private final PressoirRepository pressoirRepository;
    private final ChargePressoirRepository chargeRepository;
    private final MongoTemplate mongoTemplate;

    public PressoirService(PressoirRepository pressoirRepository, ChargePressoirRepository chargeRepository,
                           MongoTemplate mongoTemplate) {
        this.pressoirRepository = pressoirRepository;
        this.chargeRepository = chargeRepository;
        this.mongoTemplate = mongoTemplate;
    }

    public Pressoir create(CreatePressoirRequest request) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom(request.nom());
        pressoir.setLocalisation(request.localisation().toGeoJsonPoint());
        pressoir.setCapaciteJournaliere(request.capaciteJournaliere());
        pressoir.setResponsablePressoirId(request.responsablePressoirId());
        return pressoirRepository.save(pressoir);
    }

    public Pressoir findById(String id) {
        return pressoirRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Pressoir", id));
    }

    public List<Pressoir> findAll() {
        return pressoirRepository.findAll();
    }

    /** Pressoirs avec leur charge du jour : deux requêtes au total (pressoirs, puis charges en $in). */
    public List<PressoirResponse> vuesDuJour(LocalDate jour) {
        List<Pressoir> pressoirs = findAll();
        Map<String, Double> poidsParPressoir = chargeRepository
                .findByJourAndPressoirIdIn(jour.toString(), pressoirs.stream().map(Pressoir::getId).toList())
                .stream()
                .collect(Collectors.toMap(ChargePressoir::getPressoirId, ChargePressoir::getPoidsRecu));
        return pressoirs.stream()
                .map(p -> PressoirResponse.from(p, jour, poidsParPressoir.getOrDefault(p.getId(), 0.0)))
                .toList();
    }

    public PressoirResponse vueDuJour(String pressoirId, LocalDate jour) {
        return PressoirResponse.from(findById(pressoirId), jour, poidsRecu(pressoirId, jour));
    }

    public double poidsRecu(String pressoirId, LocalDate jour) {
        return chargeRepository.findByPressoirIdAndJour(pressoirId, jour.toString())
                .map(ChargePressoir::getPoidsRecu)
                .orElse(0.0);
    }

    /**
     * Réserve {@code poids} kg sur la capacité du jour, de façon atomique.
     *
     * 1. Upsert du compteur du jour ($setOnInsert poidsRecu = 0) : crée le document au
     *    premier passage de la journée, ne change rien ensuite. Si deux réceptions le
     *    créent en même temps, l'index unique {pressoirId, jour} fait échouer la seconde
     *    insertion (DuplicateKeyException) : le document existe, on continue.
     * 2. updateOne({pressoirId, jour, poidsRecu ≤ capacité − poids}, {$inc: {poidsRecu: poids}}) :
     *    la condition et l'incrément sont une seule opération, atomique au niveau du
     *    document. Si la capacité du jour serait dépassée, aucun document ne correspond
     *    (matchedCount = 0) et rien n'est modifié.
     */
    public void reserverCapacite(String pressoirId, LocalDate jour, double poids) {
        Pressoir pressoir = findById(pressoirId);
        Query compteurDuJour = Query.query(Criteria.where("pressoirId").is(pressoirId).and("jour").is(jour.toString()));
        try {
            mongoTemplate.upsert(compteurDuJour, new Update().setOnInsert("poidsRecu", 0.0), ChargePressoir.class);
        } catch (DuplicateKeyException creeEnParallele) {
            // Le compteur a été créé par une réception concurrente : il existe, c'est tout ce qu'il faut.
        }

        Query avecPlace = Query.query(Criteria.where("pressoirId").is(pressoirId).and("jour").is(jour.toString())
                .and("poidsRecu").lte(pressoir.getCapaciteJournaliere() - poids));
        if (mongoTemplate.updateFirst(avecPlace, new Update().inc("poidsRecu", poids), ChargePressoir.class)
                .getMatchedCount() == 0) {
            double dejaRecu = poidsRecu(pressoirId, jour);
            throw new BusinessRuleException(
                    "Capacité du jour dépassée au pressoir " + pressoir.getNom() + " : " + format(dejaRecu)
                            + " kg déjà reçus sur " + format(pressoir.getCapaciteJournaliere()) + " kg/jour, il reste "
                            + format(Math.max(0, pressoir.getCapaciteJournaliere() - dejaRecu)) + " kg ("
                            + format(poids) + " kg demandés)");
        }
    }

    private static String format(double kg) {
        return kg == Math.rint(kg) ? String.valueOf((long) kg) : String.valueOf(kg);
    }
}
