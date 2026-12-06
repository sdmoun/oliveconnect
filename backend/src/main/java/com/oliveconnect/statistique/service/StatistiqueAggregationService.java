package com.oliveconnect.statistique.service;

import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.pressoir.dto.CapaciteJourResponse;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.service.PressoirService;
import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import com.oliveconnect.statistique.entity.TypeStatistique;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Job de recalcul de la vue matérialisée statistiquesAgregees (règle R7).
 *
 * Un mois se calcule en deux agrégations, chacune avec un $facet : la collection
 * source n'est parcourue qu'UNE fois, et plusieurs regroupements en sortent
 * (par verger + global pour recoltes ; global, par qualité, par pressoir et par
 * pressoir×qualité pour receptionsPressoir). Les mois sont découpés au fuseau
 * métier (Africa/Tunis), comme le compteur journalier des pressoirs.
 *
 * - Toutes les 30 min : mois courant et mois précédent (une récolte clôturée le
 *   1er au matin pour une tournée de la veille reste rattachée correctement).
 * - Au démarrage : tous les mois depuis la première donnée (rattrapage), ce qui
 *   rend aussi la vue reconstructible après un changement de forme du document.
 */
@Service
public class StatistiqueAggregationService {

    private static final Logger log = LoggerFactory.getLogger(StatistiqueAggregationService.class);
    static final DateTimeFormatter PERIODE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");
    /** Garde-fou du rattrapage : pas plus de trois saisons en arrière. */
    private static final int MOIS_MAX_RATTRAPAGE = 36;

    private final MongoTemplate mongoTemplate;
    private final PressoirService pressoirService;

    public StatistiqueAggregationService(MongoTemplate mongoTemplate, PressoirService pressoirService) {
        this.mongoTemplate = mongoTemplate;
        this.pressoirService = pressoirService;
    }

    public static String periodeCourante() {
        return YearMonth.now(FuseauMetier.ZONE).format(PERIODE_FORMAT);
    }

    @Scheduled(cron = "${oliveconnect.statistiques.cron}")
    public void recalculer() {
        YearMonth courant = YearMonth.now(FuseauMetier.ZONE);
        recalculerPeriode(courant.minusMonths(1).format(PERIODE_FORMAT));
        recalculerPeriode(courant.format(PERIODE_FORMAT));
    }

    /** Rattrapage : chaque mois entre la première donnée et aujourd'hui. */
    @EventListener(ApplicationReadyEvent.class)
    public void recalculerTousLesMois() {
        YearMonth courant = YearMonth.now(FuseauMetier.ZONE);
        YearMonth premier = premiereDonnee().map(d -> YearMonth.from(d.atZone(FuseauMetier.ZONE))).orElse(courant);
        if (premier.isBefore(courant.minusMonths(MOIS_MAX_RATTRAPAGE))) {
            premier = courant.minusMonths(MOIS_MAX_RATTRAPAGE);
        }
        int nb = 0;
        for (YearMonth mois = premier; !mois.isAfter(courant); mois = mois.plusMonths(1)) {
            recalculerPeriode(mois.format(PERIODE_FORMAT));
            nb++;
        }
        log.info("Tableau de bord : {} mois recalculés ({} → {})", nb, premier, courant);
    }

    /**
     * Recalcule un mois : upsert de chaque document, puis suppression des documents
     * de ce mois qui n'ont pas été réécrits (un verger qui n'a plus de récolte
     * terminée ce mois-là, par exemple). Pas de deleteMany préalable : l'écran ne voit
     * jamais un mois vide pendant le calcul.
     */
    public void recalculerPeriode(String periode) {
        YearMonth mois = YearMonth.parse(periode, PERIODE_FORMAT);
        Instant debut = mois.atDay(1).atStartOfDay(FuseauMetier.ZONE).toInstant();
        Instant fin = mois.plusMonths(1).atDay(1).atStartOfDay(FuseauMetier.ZONE).toInstant();
        Instant calculeLe = Instant.now();

        // Valeurs par défaut explicites : l'upsert réécrit chaque champ, un mois devenu
        // vide ne garde pas les chiffres d'un calcul précédent.
        Document global = new Document("quantiteRecoltee", 0.0).append("quantiteEstimee", 0.0)
                .append("nbRecoltes", 0).append("delaiMoyenCollecteHeures", null)
                .append("poidsRecu", 0.0).append("nbBennes", 0).append("tauxRemplissageBennes", null);
        calculerRecoltes(periode, debut, fin, calculeLe, global);
        global.put("nbTourneesTerminees", (int) mongoTemplate.getCollection("tournees").countDocuments(
                new Document("statut", "TERMINEE").append("dateFin", new Document("$gte", debut).append("$lt", fin))));
        calculerReceptions(mois, debut, fin, calculeLe, global);
        ecrire(TypeStatistique.GLOBAL, StatistiqueAgregee.CIBLE_GLOBALE, periode, calculeLe, global);

        mongoTemplate.remove(Query.query(Criteria.where("periode").is(periode).and("calculeLe").lt(calculeLe)),
                StatistiqueAgregee.class);
    }

    /**
     * recoltes TERMINEE du mois (dateModification = date de clôture) → $lookup verger
     * (superficie) et tournée (début de collecte) → $facet {parVerger, global}.
     * $convert avec onError: null plutôt que $toObjectId : les références sont des
     * String côté entité, les _id des ObjectId ; un id invalide ne fait plus échouer
     * toute l'agrégation, le document ne trouve simplement rien au $lookup.
     */
    private void calculerRecoltes(String periode, Instant debut, Instant fin, Instant calculeLe, Document global) {
        Aggregation pipeline = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("statut").is("TERMINEE").and("dateModification").gte(debut).lt(fin)),
                Aggregation.stage("""
                        { $addFields: {
                            vergerObjectId: { $convert: { input: '$vergerId', to: 'objectId', onError: null, onNull: null } },
                            tourneeObjectId: { $convert: { input: '$tourneeId', to: 'objectId', onError: null, onNull: null } }
                        } }"""),
                Aggregation.lookup("vergers", "vergerObjectId", "_id", "vergerDoc"),
                Aggregation.unwind("vergerDoc", true),
                Aggregation.lookup("tournees", "tourneeObjectId", "_id", "tourneeDoc"),
                Aggregation.unwind("tourneeDoc", true),
                Aggregation.stage("""
                        { $addFields: {
                            recoltee: { $ifNull: ['$quantiteRecoltee', 0] },
                            delaiHeures: { $cond: [ { $ifNull: ['$tourneeDoc.dateDebut', false] },
                                { $divide: [ { $subtract: ['$tourneeDoc.dateDebut', '$dateCreation'] }, 3600000 ] }, null ] }
                        } }"""),
                Aggregation.stage("""
                        { $facet: {
                            parVerger: [
                                { $match: { vergerDoc: { $exists: true } } },
                                { $group: { _id: '$vergerId',
                                    quantiteRecoltee: { $sum: '$recoltee' }, quantiteEstimee: { $sum: '$quantiteEstimee' },
                                    nbRecoltes: { $sum: 1 }, delaiMoyenCollecteHeures: { $avg: '$delaiHeures' },
                                    superficie: { $first: '$vergerDoc.superficie' } } }
                            ],
                            global: [
                                { $group: { _id: null,
                                    quantiteRecoltee: { $sum: '$recoltee' }, quantiteEstimee: { $sum: '$quantiteEstimee' },
                                    nbRecoltes: { $sum: 1 }, delaiMoyenCollecteHeures: { $avg: '$delaiHeures' } } }
                            ]
                        } }""")
        );
        Document facettes = mongoTemplate.aggregate(pipeline, "recoltes", Document.class).getUniqueMappedResult();
        if (facettes == null) {
            return;
        }
        for (Document v : facettes.getList("parVerger", Document.class)) {
            double recoltee = nombre(v, "quantiteRecoltee");
            Double superficie = v.get("superficie", Number.class) != null ? v.get("superficie", Number.class).doubleValue() : null;
            Document doc = new Document("quantiteRecoltee", recoltee)
                    .append("quantiteEstimee", nombre(v, "quantiteEstimee"))
                    .append("nbRecoltes", v.getInteger("nbRecoltes"))
                    .append("delaiMoyenCollecteHeures", nombreOuNull(v, "delaiMoyenCollecteHeures"))
                    .append("rendementMoyen", superficie != null && superficie > 0 ? recoltee / superficie : null);
            ecrire(TypeStatistique.VERGER, v.getString("_id"), periode, calculeLe, doc);
        }
        facettes.getList("global", Document.class).stream().findFirst().ifPresent(g -> global
                .append("quantiteRecoltee", nombre(g, "quantiteRecoltee"))
                .append("quantiteEstimee", nombre(g, "quantiteEstimee"))
                .append("nbRecoltes", g.getInteger("nbRecoltes"))
                .append("delaiMoyenCollecteHeures", nombreOuNull(g, "delaiMoyenCollecteHeures")));
    }

    /**
     * receptionsPressoir du mois → $lookup benne (capacité, pour le taux de
     * remplissage) → $facet {global, parQualite, parPressoir, parPressoirQualite}.
     * Chaque pressoir reçoit un document, même sans réception (sa capacité du mois
     * reste une information utile).
     */
    private void calculerReceptions(YearMonth mois, Instant debut, Instant fin, Instant calculeLe, Document global) {
        String periode = mois.format(PERIODE_FORMAT);
        Aggregation pipeline = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("dateReception").gte(debut).lt(fin)),
                Aggregation.stage("{ $addFields: { benneObjectId: { $convert: { input: '$benneRessourceId', to: 'objectId', onError: null, onNull: null } } } }"),
                Aggregation.lookup("ressources", "benneObjectId", "_id", "benneDoc"),
                Aggregation.unwind("benneDoc", true),
                Aggregation.stage("""
                        { $addFields: { tauxRemplissage: { $cond: [
                            { $gt: ['$benneDoc.attributsSpecifiques.capaciteKg', 0] },
                            { $divide: ['$poids', '$benneDoc.attributsSpecifiques.capaciteKg'] }, null ] } } }"""),
                Aggregation.stage("""
                        { $facet: {
                            global: [ { $group: { _id: null, poidsRecu: { $sum: '$poids' }, nbBennes: { $sum: 1 },
                                                  tauxRemplissageBennes: { $avg: '$tauxRemplissage' } } } ],
                            parQualite: [ { $group: { _id: '$qualite', poids: { $sum: '$poids' } } } ],
                            parPressoir: [ { $group: { _id: '$pressoirId', poidsRecu: { $sum: '$poids' }, nbBennes: { $sum: 1 },
                                                       tauxRemplissageBennes: { $avg: '$tauxRemplissage' } } } ],
                            parPressoirQualite: [ { $group: { _id: { p: '$pressoirId', q: '$qualite' }, poids: { $sum: '$poids' } } } ]
                        } }""")
        );
        Document facettes = Optional.ofNullable(
                mongoTemplate.aggregate(pipeline, "receptionsPressoir", Document.class).getUniqueMappedResult())
                .orElse(new Document());

        facettes.getList("global", Document.class, List.of()).stream().findFirst().ifPresent(g -> global
                .append("poidsRecu", nombre(g, "poidsRecu"))
                .append("nbBennes", g.getInteger("nbBennes"))
                .append("tauxRemplissageBennes", nombreOuNull(g, "tauxRemplissageBennes")));
        Map<String, Double> qualiteGlobale = new HashMap<>();
        for (Document q : facettes.getList("parQualite", Document.class, List.of())) {
            qualiteGlobale.put(String.valueOf(q.get("_id")), nombre(q, "poids"));
        }
        global.append("repartitionQualite", new Document(new HashMap<>(qualiteGlobale)));

        Map<String, Document> parPressoir = new HashMap<>();
        for (Document p : facettes.getList("parPressoir", Document.class, List.of())) {
            parPressoir.put(String.valueOf(p.get("_id")), p);
        }
        Map<String, Document> qualiteParPressoir = new HashMap<>();
        for (Document pq : facettes.getList("parPressoirQualite", Document.class, List.of())) {
            Document cle = pq.get("_id", Document.class);
            qualiteParPressoir.computeIfAbsent(String.valueOf(cle.get("p")), k -> new Document())
                    .append(String.valueOf(cle.get("q")), nombre(pq, "poids"));
        }

        for (Pressoir pressoir : pressoirService.findAll()) {
            Document recu = parPressoir.get(pressoir.getId());
            double poids = recu != null ? nombre(recu, "poidsRecu") : 0;
            double capacite = capaciteCumulee(pressoir.getId(), mois);
            Document doc = new Document("poidsRecu", poids)
                    .append("nbBennes", recu != null ? recu.getInteger("nbBennes") : 0)
                    .append("tauxRemplissageBennes", recu != null ? nombreOuNull(recu, "tauxRemplissageBennes") : null)
                    .append("repartitionQualite", qualiteParPressoir.getOrDefault(pressoir.getId(), new Document()))
                    .append("capaciteCumulee", capacite)
                    .append("tauxUtilisationCapacite", capacite > 0 ? poids / capacite : null);
            ecrire(TypeStatistique.PRESSOIR, pressoir.getId(), periode, calculeLe, doc);
        }
    }

    /**
     * Capacité offerte sur les jours écoulés du mois (mois entier s'il est passé,
     * rien s'il est à venir) : planning du pressoir, qui applique les capacités
     * annoncées jour par jour, sinon la capacité habituelle.
     */
    private double capaciteCumulee(String pressoirId, YearMonth mois) {
        LocalDate aujourdhui = LocalDate.now(FuseauMetier.ZONE);
        LocalDate premier = mois.atDay(1);
        LocalDate dernier = mois.atEndOfMonth().isBefore(aujourdhui) ? mois.atEndOfMonth() : aujourdhui;
        if (dernier.isBefore(premier)) {
            return 0;
        }
        int nbJours = (int) (dernier.toEpochDay() - premier.toEpochDay()) + 1;
        return pressoirService.planning(pressoirId, premier, nbJours).stream()
                .mapToDouble(CapaciteJourResponse::capacite).sum();
    }

    private void ecrire(TypeStatistique type, String cibleId, String periode, Instant calculeLe, Document champs) {
        Update update = new Update().set("calculeLe", calculeLe);
        champs.forEach(update::set);
        mongoTemplate.upsert(Query.query(Criteria.where("type").is(type).and("cibleId").is(cibleId).and("periode").is(periode)),
                update, StatistiqueAgregee.class);
    }

    /** Date de la plus ancienne récolte terminée ou réception : point de départ du rattrapage. */
    private Optional<Instant> premiereDonnee() {
        Document recolte = mongoTemplate.getCollection("recoltes")
                .find(new Document("statut", "TERMINEE").append("dateModification", new Document("$ne", null)))
                .sort(new Document("dateModification", 1)).limit(1).first();
        Document reception = mongoTemplate.getCollection("receptionsPressoir")
                .find(new Document("dateReception", new Document("$ne", null)))
                .sort(new Document("dateReception", 1)).limit(1).first();
        return Stream.of(
                        recolte != null ? recolte.getDate("dateModification") : null,
                        reception != null ? reception.getDate("dateReception") : null)
                .filter(java.util.Objects::nonNull).map(java.util.Date::toInstant).min(Instant::compareTo);
    }

    private static double nombre(Document d, String champ) {
        Number n = d.get(champ, Number.class);
        return n != null ? n.doubleValue() : 0;
    }

    private static Double nombreOuNull(Document d, String champ) {
        Number n = d.get(champ, Number.class);
        return n != null ? n.doubleValue() : null;
    }
}
