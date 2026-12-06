package com.oliveconnect.statistique.service;

import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import com.oliveconnect.statistique.repository.StatistiqueAgregeeRepository;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Recalcule périodiquement la vue matérialisée {@link StatistiqueAgregee}
 * (règle de transformation R7) via des pipelines d'agrégation MongoDB
 * ($lookup/$group) sur les collections recoltes, tournees, vergers,
 * receptionsPressoir et ressources — jamais interrogées en direct par l'UI.
 */
@Service
public class StatistiqueAggregationService {

    private static final Logger log = LoggerFactory.getLogger(StatistiqueAggregationService.class);
    private static final DateTimeFormatter PERIODE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM")
            .withZone(ZoneId.systemDefault());

    private final MongoTemplate mongoTemplate;
    private final StatistiqueAgregeeRepository statistiqueRepository;

    public StatistiqueAggregationService(MongoTemplate mongoTemplate,
                                          StatistiqueAgregeeRepository statistiqueRepository) {
        this.mongoTemplate = mongoTemplate;
        this.statistiqueRepository = statistiqueRepository;
    }

    @Scheduled(cron = "${oliveconnect.statistiques.cron}")
    public void recalculer() {
        String periode = PERIODE_FORMAT.format(Instant.now());
        Instant[] bornes = bornesPeriode(periode);
        recalculerRendementEtDelaiParVerger(periode, bornes[0], bornes[1]);
        recalculerTauxRemplissageBennesGlobal(periode, bornes[0], bornes[1]);
        log.info("Tableau de bord recalculé pour la période {}", periode);
    }

    /** [début du mois, début du mois suivant[ dans le fuseau du serveur, pour borner chaque indicateur à sa période. */
    private Instant[] bornesPeriode(String periode) {
        YearMonth mois = YearMonth.parse(periode, DateTimeFormatter.ofPattern("yyyy-MM"));
        Instant debut = mois.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
        Instant fin = mois.plusMonths(1).atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
        return new Instant[]{debut, fin};
    }

    /**
     * Pipeline $lookup(vergers) + $lookup(tournees) + $group par verger :
     * rendement (kg récoltés / superficie) et délai moyen de collecte, bornés à la
     * période sur {@code dateModification} (date à laquelle la récolte est passée
     * TERMINEE, cf. RecolteService.terminer) — comme les deux autres indicateurs,
     * sinon le job recalcule un cumul depuis toujours à chaque exécution, sous
     * l'étiquette de la période courante (incohérent avec un tableau de bord par
     * période, cf. docs/A_FAIRE.md).
     *
     * <p>Les références ({@code vergerId}, {@code tourneeId}) sont des
     * {@code String} côté entité (choix documenté en 04-api-persistance.md :
     * pas de {@code @DBRef}), mais le {@code _id} des collections référencées
     * reste un {@code ObjectId} natif Mongo — {@code $lookup} compare les
     * valeurs BSON telles quelles, donc une comparaison string/ObjectId ne
     * matche jamais. D'où la conversion explicite en ObjectId avant chaque
     * {@code $lookup}, par {@code $convert} avec {@code onError: null} plutôt que
     * {@code $toObjectId} : un seul identifiant invalide faisait échouer toute
     * l'agrégation (ConversionFailure). Désormais ce document ne trouve
     * simplement rien au {@code $lookup} et l'{@code $unwind} l'écarte.</p>
     */
    private void recalculerRendementEtDelaiParVerger(String periode, Instant debut, Instant fin) {
        Aggregation pipeline = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("statut").is("TERMINEE")
                        .and("dateModification").gte(debut).lt(fin)),
                Aggregation.stage("""
                        { $addFields: {
                            vergerObjectId: { $convert: { input: '$vergerId', to: 'objectId', onError: null, onNull: null } },
                            tourneeObjectId: { $convert: { input: '$tourneeId', to: 'objectId', onError: null, onNull: null } }
                        } }
                        """),
                Aggregation.lookup("vergers", "vergerObjectId", "_id", "vergerDoc"),
                Aggregation.unwind("vergerDoc"),
                Aggregation.lookup("tournees", "tourneeObjectId", "_id", "tourneeDoc"),
                Aggregation.unwind("tourneeDoc", true),
                Aggregation.stage("""
                        { $addFields: {
                            delaiHeuresCalc: {
                                $cond: [
                                    { $and: [ { $ifNull: ['$tourneeDoc.dateDebut', false] } ] },
                                    { $divide: [ { $subtract: ['$tourneeDoc.dateDebut', '$dateCreation'] }, 3600000 ] },
                                    null
                                ]
                            }
                        } }
                        """),
                Aggregation.group("vergerId")
                        .sum("quantiteRecoltee").as("totalRecolte")
                        .avg("delaiHeuresCalc").as("delaiMoyenCollecteHeures")
                        .first("vergerDoc.superficie").as("superficie"),
                Aggregation.stage("""
                        { $project: {
                            vergerId: '$_id',
                            delaiMoyenCollecteHeures: 1,
                            rendementMoyen: {
                                $cond: [ { $gt: ['$superficie', 0] }, { $divide: ['$totalRecolte', '$superficie'] }, null ]
                            }
                        } }
                        """)
        );

        AggregationResults<Document> results = mongoTemplate.aggregate(pipeline, "recoltes", Document.class);
        for (Document row : results.getMappedResults()) {
            String vergerId = row.getString("vergerId");
            Double rendement = row.get("rendementMoyen", Number.class) != null
                    ? row.get("rendementMoyen", Number.class).doubleValue() : null;
            Double delai = row.get("delaiMoyenCollecteHeures", Number.class) != null
                    ? row.get("delaiMoyenCollecteHeures", Number.class).doubleValue() : null;

            Query query = Query.query(Criteria.where("vergerId").is(vergerId).and("periode").is(periode));
            Update update = new Update()
                    .set("vergerId", vergerId)
                    .set("periode", periode)
                    .set("rendementMoyen", rendement)
                    .set("delaiMoyenCollecteHeures", delai)
                    .set("calculeLe", Instant.now());
            mongoTemplate.upsert(query, update, StatistiqueAgregee.class);
        }
    }

    /**
     * Pipeline $lookup(ressources) + $group global : taux de remplissage
     * moyen des bennes au pressoir, tous vergers confondus, borné à la période sur
     * {@code dateReception} — sinon ce taux moyenne l'historique complet des
     * réceptions à chaque exécution, quelle que soit la période visée par le
     * tableau de bord (cf. docs/A_FAIRE.md). Même conversion tolérante ($convert)
     * que ci-dessus, pour la même raison (benneRessourceId est un String,
     * ressources._id un ObjectId).
     */
    private void recalculerTauxRemplissageBennesGlobal(String periode, Instant debut, Instant fin) {
        Aggregation pipeline = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("dateReception").gte(debut).lt(fin)),
                Aggregation.stage("{ $addFields: { benneObjectId: { $convert: { input: '$benneRessourceId', to: 'objectId', onError: null, onNull: null } } } }"),
                Aggregation.lookup("ressources", "benneObjectId", "_id", "benneDoc"),
                Aggregation.unwind("benneDoc"),
                Aggregation.stage("""
                        { $addFields: {
                            capaciteKg: '$benneDoc.attributsSpecifiques.capaciteKg',
                            tauxRemplissage: {
                                $cond: [
                                    { $gt: ['$benneDoc.attributsSpecifiques.capaciteKg', 0] },
                                    { $divide: ['$poids', '$benneDoc.attributsSpecifiques.capaciteKg'] },
                                    null
                                ]
                            }
                        } }
                        """),
                Aggregation.group().avg("tauxRemplissage").as("tauxRemplissageMoyen")
        );

        AggregationResults<Document> results = mongoTemplate.aggregate(pipeline, "receptionsPressoir", Document.class);
        Document row = results.getUniqueMappedResult();
        Double taux = row != null && row.get("tauxRemplissageMoyen", Number.class) != null
                ? row.get("tauxRemplissageMoyen", Number.class).doubleValue() : null;

        Query query = Query.query(
                Criteria.where("vergerId").is(StatistiqueAgregee.GLOBAL_PRESSOIRS).and("periode").is(periode));
        Update update = new Update()
                .set("vergerId", StatistiqueAgregee.GLOBAL_PRESSOIRS)
                .set("periode", periode)
                .set("tauxRemplissageBennes", taux)
                .set("calculeLe", Instant.now());
        mongoTemplate.upsert(query, update, StatistiqueAgregee.class);
    }
}
