package com.oliveconnect.pressoir.service;

import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.RequeteInvalideException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.pressoir.dto.CapaciteJourResponse;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.pressoir.dto.CreatePressoirRequest;
import com.oliveconnect.pressoir.dto.PressoirResponse;
import com.oliveconnect.pressoir.entity.ChargePressoir;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.ChargePressoirRepository;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import org.bson.Document;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.BasicQuery;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PressoirService {

    private final PressoirRepository pressoirRepository;
    private final ChargePressoirRepository chargeRepository;
    private final MongoTemplate mongoTemplate;
    private final ApplicationEventPublisher evenements;

    /** Les responsables de collecte sont prévenus quand la charge du jour franchit ce seuil. */
    static final double SEUIL_SATURATION = 0.85;
    /** Une capacité s'annonce pour aujourd'hui et jusqu'à ce nombre de jours à l'avance. */
    static final int HORIZON_ANNONCE_JOURS = 14;

    public PressoirService(PressoirRepository pressoirRepository, ChargePressoirRepository chargeRepository,
                           MongoTemplate mongoTemplate, ApplicationEventPublisher evenements) {
        this.pressoirRepository = pressoirRepository;
        this.chargeRepository = chargeRepository;
        this.mongoTemplate = mongoTemplate;
        this.evenements = evenements;
    }

    public Pressoir create(CreatePressoirRequest request) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom(request.nom());
        pressoir.setLocalisation(request.localisation().toGeoJsonPoint());
        pressoir.setCapaciteJournaliere(request.capaciteJournaliere());
        pressoir.setResponsablePressoirId(request.responsablePressoirId());
        return pressoirRepository.save(pressoir);
    }

    /** Un pressoir = un compte : le pressoir référence son compte responsable (référence tenue des deux côtés). */
    public void definirResponsable(String pressoirId, String utilisateurId) {
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(pressoirId)),
                new Update().set("responsablePressoirId", utilisateurId), Pressoir.class);
    }

    /** Libère le pressoir, seulement s'il pointe encore vers ce compte (filtre conditionnel, atomique). */
    public void retirerResponsable(String pressoirId, String utilisateurId) {
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(pressoirId).and("responsablePressoirId").is(utilisateurId)),
                new Update().unset("responsablePressoirId"), Pressoir.class);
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
        Map<String, ChargePressoir> chargeParPressoir = chargeRepository
                .findByJourAndPressoirIdIn(jour.toString(), pressoirs.stream().map(Pressoir::getId).toList())
                .stream()
                .collect(Collectors.toMap(ChargePressoir::getPressoirId, Function.identity()));
        return pressoirs.stream()
                .map(p -> PressoirResponse.from(p, jour, chargeParPressoir.get(p.getId())))
                .toList();
    }

    public PressoirResponse vueDuJour(String pressoirId, LocalDate jour) {
        return PressoirResponse.from(findById(pressoirId), jour, charge(pressoirId, jour).orElse(null));
    }

    public double poidsRecu(String pressoirId, LocalDate jour) {
        return charge(pressoirId, jour).map(ChargePressoir::getPoidsRecu).orElse(0.0);
    }

    private Optional<ChargePressoir> charge(String pressoirId, LocalDate jour) {
        return chargeRepository.findByPressoirIdAndJour(pressoirId, jour.toString());
    }

    /** Capacité qui s'applique ce jour-là : celle annoncée par le pressoir, sinon l'habituelle. */
    private static double capaciteDuJour(Pressoir pressoir, ChargePressoir charge) {
        return charge != null && charge.getCapaciteAnnoncee() != null
                ? charge.getCapaciteAnnoncee() : pressoir.getCapaciteJournaliere();
    }

    // --- Capacité de traitement communiquée par le responsable du pressoir ---------------

    /**
     * Planning d'un pressoir sur {@code nbJours} jours à partir de {@code debut} : une
     * requête (intervalle de jours servi par l'index {pressoirId, jour}), les jours sans
     * document prennent la capacité habituelle et zéro kg reçu.
     */
    public List<CapaciteJourResponse> planning(String pressoirId, LocalDate debut, int nbJours) {
        Pressoir pressoir = findById(pressoirId);
        LocalDate fin = debut.plusDays(nbJours - 1L);
        Map<String, ChargePressoir> parJour = chargeRepository
                .findPlanning(pressoirId, debut.toString(), fin.toString()).stream()
                .collect(Collectors.toMap(ChargePressoir::getJour, Function.identity()));
        return debut.datesUntil(fin.plusDays(1)).map(jour -> {
            ChargePressoir charge = parJour.get(jour.toString());
            double capacite = capaciteDuJour(pressoir, charge);
            double recu = charge != null ? charge.getPoidsRecu() : 0;
            boolean annoncee = charge != null && charge.getCapaciteAnnoncee() != null;
            return new CapaciteJourResponse(jour, capacite, annoncee, annoncee ? charge.getMotifCapacite() : null,
                    recu, Math.max(0, capacite - recu));
        }).toList();
    }

    /**
     * Le responsable du pressoir communique sa capacité de traitement pour un jour (null =
     * retour à la capacité habituelle). Écrite dans le document du jour par un upsert :
     * l'import horaire de la capacité habituelle (capacite-pressoirs.json) ne l'écrase pas.
     * Une capacité inférieure au poids déjà reçu est acceptée (fermeture anticipée) : il
     * ne reste simplement plus de place.
     */
    public CapaciteJourResponse annoncerCapacite(String pressoirId, LocalDate jour, Double capacite, String motif) {
        Pressoir pressoir = findById(pressoirId);
        LocalDate aujourdhui = FuseauMetier.jour(Instant.now());
        if (jour.isBefore(aujourdhui) || jour.isAfter(aujourdhui.plusDays(HORIZON_ANNONCE_JOURS))) {
            throw new RequeteInvalideException("La capacité s'annonce pour aujourd'hui ou les "
                    + HORIZON_ANNONCE_JOURS + " jours suivants");
        }
        String motifNettoye = motif != null && !motif.isBlank() ? motif.strip() : null;
        Update update = capacite != null
                ? new Update().set("capaciteAnnoncee", capacite).set("motifCapacite", motifNettoye)
                : new Update().unset("capaciteAnnoncee").unset("motifCapacite");
        update.setOnInsert("poidsRecu", 0.0);
        Query duJour = Query.query(Criteria.where("pressoirId").is(pressoirId).and("jour").is(jour.toString()));
        try {
            mongoTemplate.upsert(duJour, update, ChargePressoir.class);
        } catch (DuplicateKeyException creeEnParallele) {
            mongoTemplate.updateFirst(duJour, update, ChargePressoir.class);
        }
        evenements.publishEvent(new CapaciteAnnonceeEvent(pressoir.getNom(), jour, capacite,
                pressoir.getCapaciteJournaliere(), motifNettoye));
        return planning(pressoirId, jour, 1).get(0);
    }

    /**
     * Réserve {@code poids} kg sur la capacité du jour, de façon atomique.
     *
     * 1. Upsert du compteur du jour ($setOnInsert poidsRecu = 0) : crée le document au
     *    premier passage de la journée, ne change rien ensuite. Si deux réceptions le
     *    créent en même temps, l'index unique {pressoirId, jour} fait échouer la seconde
     *    insertion (DuplicateKeyException) : le document existe, on continue.
     * 2. findAndModify({pressoirId, jour, $expr: poidsRecu + poids ≤ capacité du jour},
     *    {$inc: {poidsRecu: poids}}) : la capacité du jour est lue DANS le document
     *    ($ifNull : l'annoncée, sinon l'habituelle), la condition et l'incrément forment
     *    une seule opération atomique au niveau du document. Si la capacité serait
     *    dépassée, aucun document ne correspond et rien n'est modifié.
     * 3. Le document renvoyé (après incrément) dit si CETTE réception a franchi le seuil
     *    de saturation : une seule réception le franchit, une seule alerte part.
     */
    public void reserverCapacite(String pressoirId, LocalDate jour, double poids) {
        Pressoir pressoir = findById(pressoirId);
        Query compteurDuJour = Query.query(Criteria.where("pressoirId").is(pressoirId).and("jour").is(jour.toString()));
        try {
            mongoTemplate.upsert(compteurDuJour, new Update().setOnInsert("poidsRecu", 0.0), ChargePressoir.class);
        } catch (DuplicateKeyException creeEnParallele) {
            // Le compteur a été créé par une réception concurrente : il existe, c'est tout ce qu'il faut.
        }

        Query avecPlace = new BasicQuery(new Document("pressoirId", pressoirId).append("jour", jour.toString())
                .append("$expr", new Document("$lte", List.of(
                        new Document("$add", List.of("$poidsRecu", poids)),
                        new Document("$ifNull", List.of("$capaciteAnnoncee", pressoir.getCapaciteJournaliere()))))));
        ChargePressoir apres = mongoTemplate.findAndModify(avecPlace, new Update().inc("poidsRecu", poids),
                FindAndModifyOptions.options().returnNew(true), ChargePressoir.class);
        if (apres == null) {
            ChargePressoir actuelle = charge(pressoirId, jour).orElse(null);
            double dejaRecu = actuelle != null ? actuelle.getPoidsRecu() : 0;
            double capacite = capaciteDuJour(pressoir, actuelle);
            throw new BusinessRuleException(
                    "Capacité du jour dépassée au pressoir " + pressoir.getNom() + " : " + format(dejaRecu)
                            + " kg déjà reçus sur " + format(capacite) + " kg ce jour-là, il reste "
                            + format(Math.max(0, capacite - dejaRecu)) + " kg (" + format(poids) + " kg demandés)");
        }
        double capacite = capaciteDuJour(pressoir, apres);
        double avant = apres.getPoidsRecu() - poids;
        if (capacite > 0 && avant < SEUIL_SATURATION * capacite && apres.getPoidsRecu() >= SEUIL_SATURATION * capacite) {
            evenements.publishEvent(new PressoirPresquePleinEvent(pressoir.getNom(), jour, apres.getPoidsRecu(), capacite));
        }
    }

    private static String format(double kg) {
        return kg == Math.rint(kg) ? String.valueOf((long) kg) : String.valueOf(kg);
    }
}
