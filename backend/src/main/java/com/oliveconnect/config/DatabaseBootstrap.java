package com.oliveconnect.config;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.verger.entity.Verger;
import com.mongodb.client.model.ReplaceOptions;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeospatialIndex;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver.IndexDefinitionHolder;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.mapping.MongoPersistentEntity;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Prépare la base au tout premier instant du démarrage, avant tout autre bean
 * (SmartInitializingSingleton s'exécute avant ContextRefreshedEvent, donc avant
 * que le TaskScheduler des @Scheduled ne puisse tourner et avant les
 * ApplicationRunner/CommandLineRunner comme le seed admin) :
 * 0. migrations idempotentes : anciens statuts de ressource obsolètes (avant
 *    toute lecture qui échouerait sur une valeur d'enum inconnue) et
 *    statutCompte manquant sur d'anciens utilisateurs ;
 * 1. collections time series (doit précéder tout import, sinon le premier
 *    insert recrée une collection normale) ;
 * 2. suppression idempotente des index obsolètes ;
 * 3. création explicite des index déclarés par annotation (@Indexed,
 *    @CompoundIndex, @GeoSpatialIndexed) — auto-index-creation reste à false :
 *    ce composant en tient lieu, avec un ordre garanti et observable ;
 * 4. validateurs $jsonSchema (diapo 5 et 35 du cours) ;
 * 5. migration idempotente des parcelles anciennement embarquées dans
 *    vergers vers leur propre collection parcelles — après les validateurs,
 *    pour que le $unset du tableau ne soit plus refusé par l'ancien
 *    validateur de vergers (qui exigeait parcelles) et que les parcelles
 *    migrées soient contrôlées par celui de parcelles.
 */
@Component
public class DatabaseBootstrap implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(DatabaseBootstrap.class);

    private final MongoTemplate mongoTemplate;
    private final MongoMappingContext mappingContext;

    public DatabaseBootstrap(MongoTemplate mongoTemplate, MongoMappingContext mappingContext) {
        this.mongoTemplate = mongoTemplate;
        this.mappingContext = mappingContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        migrerStatutsRessourceObsoletes();
        migrerStatutCompteManquant();
        migrerCapaciteJournalierePressoirs();
        creerCollectionsTimeSeries();
        nettoyerDoublonsMesures();
        supprimerIndexObsoletes();
        creerIndexDeclares();
        creerIndexGeospatiaux();
        appliquerValidateursSchema();
        migrerParcellesEmbarquees();
        retirerRecoltesAnnuleesDesTournees();
        reconstruireChargesPressoir();
        garantirUnCompteParPressoir();
    }

    // ------------------------------------------------------------------
    // 0. Migration des statuts de ressource obsolètes
    // ------------------------------------------------------------------

    /**
     * L'ancien statut "AFFECTE" (disponibilité globale, remplacée par un calcul
     * par date à partir de tournees.ressourcesAffectees) n'existe plus dans
     * l'enum StatutRessource : le lire depuis un document existant lèverait une
     * erreur de désérialisation. Migration par updateMulti (document brut, pas
     * de passage par l'entité Ressource) donc idempotente : sans document
     * "AFFECTE" restant, elle ne modifie plus rien aux exécutions suivantes.
     */
    void migrerStatutsRessourceObsoletes() {
        long modifies = mongoTemplate.updateMulti(
                new Query(Criteria.where("statut").is("AFFECTE")),
                new Update().set("statut", "DISPONIBLE"),
                "ressources"
        ).getModifiedCount();
        if (modifies > 0) {
            log.info("{} ressource(s) migrée(s) de l'ancien statut AFFECTE vers DISPONIBLE", modifies);
        }
    }

    /**
     * Les documents utilisateur créés avant l'introduction de statutCompte
     * n'ont pas cette clé en base. Lue via l'entité Utilisateur, l'absence de
     * la clé se résout déjà à VALIDE (valeur par défaut du champ Java) — mais
     * une requête Mongo qui filtre directement sur statutCompte (ex.
     * findByRoleAndStatutCompte) ne voit jamais un champ absent, même s'il
     * "vaudrait" VALIDE côté Java. Cette migration aligne la base sur cette
     * valeur par défaut pour que de telles requêtes restent correctes.
     * Idempotente : sans document sans statutCompte restant, elle ne modifie
     * plus rien aux exécutions suivantes.
     */
    void migrerStatutCompteManquant() {
        long modifies = mongoTemplate.updateMulti(
                new Query(Criteria.where("statutCompte").exists(false)),
                new Update().set("statutCompte", "VALIDE"),
                "utilisateurs"
        ).getModifiedCount();
        if (modifies > 0) {
            log.info("{} utilisateur(s) migré(s) : statutCompte renseigné à VALIDE", modifies);
        }
    }

    // ------------------------------------------------------------------
    // 1. Collections time series
    // ------------------------------------------------------------------

    private void creerCollectionsTimeSeries() {
        creerCollectionTimeSeriesSiAbsente(DonneeMeteo.class);
        creerCollectionTimeSeriesSiAbsente(DonneeCapteurMaturite.class);
    }

    private void creerCollectionTimeSeriesSiAbsente(Class<?> entityClass) {
        if (!mongoTemplate.collectionExists(entityClass)) {
            mongoTemplate.createCollection(entityClass);
            log.info("Collection time series créée pour {}", entityClass.getSimpleName());
        }
    }

    // ------------------------------------------------------------------
    // 1 bis. Doublons de mesures (donneesMeteo / donneesCapteurMaturite)
    // antérieurs à l'import idempotent (voir 02-schema-nosql.md : pas
    // d'index unique possible sur une collection time series)
    // ------------------------------------------------------------------

    /**
     * Avant que l'import ne devienne idempotent (contrôle d'existence par
     * vergerId + date), chaque passage du job planifié réinsérait les mêmes
     * relevés de l'exemple fourni (donc : plusieurs documents identiques pour
     * un même vergerId + date). Migration idempotente par groupe de doublons
     * (ne modifie plus rien une fois les doublons éliminés) : conserve le
     * premier document de chaque groupe, supprime les autres.
     */
    void nettoyerDoublonsMesures() {
        nettoyerDoublons("donneesMeteo");
        nettoyerDoublons("donneesCapteurMaturite");
    }

    private void nettoyerDoublons(String collection) {
        Aggregation pipeline = Aggregation.newAggregation(
                Aggregation.group("vergerId", "date").push("_id").as("ids").count().as("total"),
                Aggregation.match(Criteria.where("total").gt(1))
        );
        AggregationResults<Document> groupesDoublons = mongoTemplate.aggregate(pipeline, collection, Document.class);
        long supprimes = 0;
        for (Document groupe : groupesDoublons.getMappedResults()) {
            List<Object> ids = groupe.getList("ids", Object.class);
            List<Object> aSupprimer = ids.subList(1, ids.size());
            supprimes += mongoTemplate.remove(
                    new Query(Criteria.where("_id").in(aSupprimer)), collection
            ).getDeletedCount();
        }
        if (supprimes > 0) {
            log.info("{} doublon(s) supprimé(s) dans {} (même vergerId + date, import pré-idempotent)",
                    supprimes, collection);
        }
    }

    // ------------------------------------------------------------------
    // 2. Index obsolètes (supprimés lors de l'audit NoSQL : simples devenus
    // redondants ou non utilisés par aucune requête)
    // ------------------------------------------------------------------

    private void supprimerIndexObsoletes() {
        supprimerIndexSiExiste(Recolte.class, "vergerId_1");
        supprimerIndexSiExiste(Recolte.class, "statut_1");
        supprimerIndexSiExiste(AlerteVerger.class, "vergerId_1");
        supprimerIndexSiExiste(Notification.class, "destinataireId_1");
        supprimerIndexSiExiste(Verger.class, "agriculteurId_1");
        // Ancienne clé {vergerId, periode} : remplacée par {type, cibleId, periode} (vue polymorphe).
        supprimerIndexSiExiste(com.oliveconnect.statistique.entity.StatistiqueAgregee.class, "verger_periode_idx");
        // Documents de l'ancienne forme (sans type) : données dérivées, supprimées ici AVANT la
        // création de l'index unique {type, cibleId, periode} (ils y seraient en doublon sur
        // null), puis recalculées au démarrage par StatistiqueAggregationService.recalculerTousLesMois.
        long anciens = mongoTemplate.getCollection("statistiquesAgregees")
                .deleteMany(new Document("type", new Document("$exists", false))).getDeletedCount();
        if (anciens > 0) {
            log.info("{} statistiques de l'ancienne forme supprimées (recalculées au démarrage)", anciens);
        }
    }

    private void supprimerIndexSiExiste(Class<?> entityClass, String nomIndex) {
        IndexOperations indexOps = mongoTemplate.indexOps(entityClass);
        boolean existe = indexOps.getIndexInfo().stream()
                .anyMatch(info -> info.getName().equals(nomIndex));
        if (existe) {
            indexOps.dropIndex(nomIndex);
            log.info("Index obsolète '{}' supprimé sur {}", nomIndex, entityClass.getSimpleName());
        }
    }

    // ------------------------------------------------------------------
    // 3. Index déclarés par annotation (équivalent explicite de
    // spring.data.mongodb.auto-index-creation=true)
    // ------------------------------------------------------------------

    private void creerIndexDeclares() {
        MongoPersistentEntityIndexResolver resolver = new MongoPersistentEntityIndexResolver(mappingContext);
        for (MongoPersistentEntity<?> entity : mappingContext.getPersistentEntities()) {
            if (!entity.isAnnotationPresent(org.springframework.data.mongodb.core.mapping.Document.class)) {
                continue;
            }
            for (IndexDefinitionHolder indexDefinition : resolver.resolveIndexForEntity(entity)) {
                mongoTemplate.indexOps(indexDefinition.getCollection()).ensureIndex(indexDefinition);
            }
        }
        log.info("Index déclarés par annotation créés/vérifiés");
    }

    // ------------------------------------------------------------------
    // 3 bis. Index géospatiaux (2dsphere) déclarés explicitement, plutôt que
    // par @GeoSpatialIndexed : cette annotation porte un attribut bucketSize
    // (hérité de l'ancien index 2d/geoHaystack) que MongoPersistentEntityIndexResolver
    // journalise comme obsolète à chaque résolution — y compris quand il n'est
    // pas renseigné, puisque l'annotation lui donne toujours une valeur par
    // défaut. GeospatialIndex (même API, sans passer par l'annotation) ne porte
    // bucketSize que pour un index GEO_HAYSTACK ; pour GEO_2DSPHERE il est
    // simplement absent des options envoyées à MongoDB.
    // ------------------------------------------------------------------

    private void creerIndexGeospatiaux() {
        // Nom identique à celui que créait l'ancienne @GeoSpatialIndexed (le nom
        // du champ, sans suffixe) : une base déjà en place ne doit rien voir
        // changer. MongoDB, sans nom explicite, aurait généré "localisation_2dsphere"
        // et serait entré en conflit (IndexOptionsConflict) avec l'index existant.
        creerIndexGeospatial("vergers", "localisation");
        creerIndexGeospatial("alertes", "geolocalisation");
    }

    /**
     * Si un index différent existe déjà sur ce champ (même motif de clé, nom
     * différent — ex. l'ancien nom auto-généré par Mongo avant qu'on ne nomme
     * nous-mêmes l'index), MongoDB refuse d'en créer un second identique sous
     * un autre nom (IndexOptionsConflict) : on journalise et on conserve
     * l'index existant plutôt que de faire planter le démarrage. Il reste
     * fonctionnellement équivalent (même champ, même type 2dsphere).
     */
    void creerIndexGeospatial(String collection, String champ) {
        try {
            mongoTemplate.indexOps(collection).ensureIndex(
                    new GeospatialIndex(champ).named(champ).typed(GeoSpatialIndexType.GEO_2DSPHERE));
            log.info("Index géospatial (2dsphere) '{}' créé/vérifié sur {}", champ, collection);
        } catch (DataAccessException e) {
            log.warn("Index géospatial '{}' sur {} : un index existe déjà sur ce champ sous un autre nom "
                    + "— conservé tel quel ({})", champ, collection, e.getMostSpecificCause().getMessage());
        }
    }

    // ------------------------------------------------------------------
    // 4. Validateurs $jsonSchema (diapo 5 : « Schema-free ≠ sans schéma » ;
    // diapo 35 : syntaxe required/bsonType/properties/enum)
    // ------------------------------------------------------------------

    private void appliquerValidateursSchema() {
        appliquerValidateur("recoltes", schemaRecoltes());
        appliquerValidateur("receptionsPressoir", schemaReceptionsPressoir());
        appliquerValidateur("vergers", schemaVergers());
        appliquerValidateur("parcelles", schemaParcelles());
    }

    private void appliquerValidateur(String collection, Document jsonSchema) {
        Document validator = new Document("$jsonSchema", jsonSchema);
        if (mongoTemplate.collectionExists(collection)) {
            mongoTemplate.getDb().runCommand(new Document("collMod", collection)
                    .append("validator", validator)
                    .append("validationAction", "error"));
        } else {
            mongoTemplate.getDb().runCommand(new Document("create", collection)
                    .append("validator", validator)
                    .append("validationAction", "error"));
        }
    }

    private Document schemaRecoltes() {
        return new Document("bsonType", "object")
                .append("required", List.of("vergerId", "agriculteurId", "type", "statut",
                        "dateSouhaitee", "quantiteEstimee"))
                .append("properties", new Document()
                        .append("type", new Document("enum", List.of("PLANIFIEE", "URGENTE")))
                        .append("statut", new Document("enum", List.of(
                                "DEMANDEE", "VALIDEE", "PLANIFIEE", "EN_COURS", "TERMINEE", "ANNULEE")))
                        .append("quantiteEstimee", new Document("bsonType", List.of("double", "int"))
                                .append("exclusiveMinimum", true)
                                .append("minimum", 0)));
    }

    private Document schemaReceptionsPressoir() {
        return new Document("bsonType", "object")
                .append("required", List.of("tourneeId", "pressoirId", "benneRessourceId",
                        "poids", "qualite", "dateReception"))
                .append("properties", new Document()
                        .append("poids", new Document("bsonType", List.of("double", "int"))
                                .append("exclusiveMinimum", true)
                                .append("minimum", 0))
                        .append("qualite", new Document("enum", List.of("EXTRA", "COURANTE", "LAMPANTE"))));
    }

    private Document schemaVergers() {
        return new Document("bsonType", "object")
                .append("required", List.of("nom", "agriculteurId", "localisation", "superficie", "statut"))
                .append("properties", new Document()
                        .append("statut", new Document("enum", List.of(
                                "EN_ATTENTE", "MATURITE_OPTIMALE", "EN_COURS_RECOLTE", "RECOLTE", "PROBLEME_SIGNALE")))
                        .append("localisation", new Document("bsonType", "object")
                                .append("required", List.of("type", "coordinates"))
                                .append("properties", new Document()
                                        .append("type", new Document("enum", List.of("Point")))
                                        .append("coordinates", new Document("bsonType", "array")
                                                .append("minItems", 2)
                                                .append("maxItems", 2)))));
    }

    /**
     * Parcelles en collection propre (relation un-à-plusieurs, référence vergerId
     * portée par l'enfant). La cardinalité 1..* (au moins une parcelle par verger)
     * n'est plus vérifiable ici — un validateur ne voit qu'un document à la fois —
     * et reste imposée côté applicatif (@NotEmpty sur CreateVergerRequest.parcelles).
     */
    private Document schemaParcelles() {
        return new Document("bsonType", "object")
                .append("required", List.of("vergerId", "nom", "superficie"))
                .append("properties", new Document()
                        .append("vergerId", new Document("bsonType", "string"))
                        .append("nom", new Document("bsonType", "string"))
                        .append("superficie", new Document("bsonType", List.of("double", "int"))
                                .append("minimum", 0))
                        .append("nombreArbres", new Document("bsonType", List.of("int", "long"))
                                .append("minimum", 0)));
    }

    // ------------------------------------------------------------------
    // 5. Migration : parcelles embarquées -> collection parcelles
    // ------------------------------------------------------------------

    /**
     * Les vergers créés avant le passage en référence portent encore un tableau
     * parcelles embarqué. Chaque parcelle est recopiée dans la collection
     * parcelles avec vergerId, puis le tableau est retiré du verger.
     * Idempotente : l'upsert par _id ne crée pas de doublon si la migration est
     * interrompue puis rejouée (une parcelle sans _id reçoit un _id déterministe
     * vergerId-index), et un verger sans tableau parcelles n'est plus sélectionné.
     */
    // ------------------------------------------------------------------
    // Récoltes annulées restées dans une tournée planifiée
    // ------------------------------------------------------------------

    /**
     * Avant la correction de RecolteService.annuler, annuler une récolte planifiée
     * la laissait dans tournees.recolteIds (et gardait recoltes.tourneeId) : au
     * démarrage de la tournée, elle repassait EN_COURS. Cette migration défait
     * les deux côtés de la référence pour les données déjà en base : un
     * updateMany($pull) sur les tournées PLANIFIEE, un updateMany($unset) sur les
     * récoltes. Idempotente : rejouée, elle ne modifie plus rien.
     */
    // ------------------------------------------------------------------
    // Capacité des pressoirs : journalière (compteur par jour dans chargesPressoir)
    // ------------------------------------------------------------------

    /**
     * Les pressoirs avaient une capacité totale (capaciteTotale) et un stock restant
     * décrémenté à chaque réception (capaciteDisponible). La capacité est désormais
     * journalière : capaciteTotale devient capaciteJournaliere ($rename) et
     * capaciteDisponible disparaît ($unset), remplacée par le compteur du jour.
     * Idempotente : sans document portant capaciteTotale, elle ne modifie plus rien.
     */
    void migrerCapaciteJournalierePressoirs() {
        long modifies = mongoTemplate.updateMulti(
                new Query(Criteria.where("capaciteTotale").exists(true)),
                new Update().rename("capaciteTotale", "capaciteJournaliere").unset("capaciteDisponible"),
                "pressoirs").getModifiedCount();
        if (modifies > 0) {
            log.info("{} pressoir(s) migré(s) vers une capacité journalière", modifies);
        }
    }

    /**
     * Un pressoir = un compte.
     * 1. Index unique PARTIEL {profil.pressoirId: 1} limité aux documents
     *    role = RESPONSABLE_PRESSOIR ayant un pressoirId de type chaîne : les autres comptes n'ont pas de pressoir, un index
     *    unique classique les verrait tous en doublon sur la valeur absente. C'est la
     *    garantie en base, qui tient même face à deux créations simultanées.
     * 2. Référence inverse pressoirs.responsablePressoirId rattrapée depuis les comptes
     *    existants (créés avant que le service ne la tienne à jour). Idempotent.
     * Si des doublons existent déjà, l'index ne peut pas être créé : on le journalise
     * (à corriger dans l'écran Comptes) sans bloquer le démarrage.
     */
    void garantirUnCompteParPressoir() {
        // $type "string" : un compte sans pressoir (champ absent ou null) est hors de l'index ;
        // sinon l'index unique verrait deux comptes sans pressoir en doublon sur null.
        com.mongodb.client.model.IndexOptions options = new com.mongodb.client.model.IndexOptions()
                .name("un_compte_par_pressoir").unique(true)
                .partialFilterExpression(new Document("role", "RESPONSABLE_PRESSOIR")
                        .append("profil.pressoirId", new Document("$type", "string")));
        try {
            try {
                mongoTemplate.getCollection("utilisateurs").createIndex(new Document("profil.pressoirId", 1), options);
            } catch (com.mongodb.MongoCommandException definitionChangee) {
                if (definitionChangee.getErrorCode() != 85 && definitionChangee.getErrorCode() != 86) {
                    throw definitionChangee;
                }
                // IndexOptionsConflict / IndexKeySpecsConflict : ancienne définition, on la remplace.
                mongoTemplate.getCollection("utilisateurs").dropIndex("un_compte_par_pressoir");
                mongoTemplate.getCollection("utilisateurs").createIndex(new Document("profil.pressoirId", 1), options);
            }
        } catch (com.mongodb.MongoException doublons) {
            log.warn("Index un_compte_par_pressoir non créé : plusieurs comptes responsables sur un même pressoir ({})",
                    doublons.getMessage());
        }
        for (Document compte : mongoTemplate.getCollection("utilisateurs")
                .find(new Document("role", "RESPONSABLE_PRESSOIR").append("profil.pressoirId", new Document("$exists", true)))) {
            String pressoirId = compte.get("profil", Document.class).getString("pressoirId");
            if (pressoirId != null && org.bson.types.ObjectId.isValid(pressoirId)) {
                mongoTemplate.getCollection("pressoirs").updateOne(
                        new Document("_id", new org.bson.types.ObjectId(pressoirId)),
                        new Document("$set", new Document("responsablePressoirId", compte.getObjectId("_id").toHexString())));
            }
        }
    }

    /**
     * Réconciliation des compteurs journaliers (motif Computed) à partir de la source de
     * vérité, receptionsPressoir : un seul pipeline d'agrégation côté serveur —
     * $group par (pressoirId, jour au fuseau Africa/Tunis) avec $sum des poids, puis
     * $merge dans chargesPressoir sur la clé {pressoirId, jour} (servie par l'index
     * unique). whenMatched ($set de poidsRecu) rend l'opération idempotente : rejouée, elle
     * réécrit les mêmes valeurs. Elle répare aussi un compteur qui aurait divergé
     * (ex. réception refusée après l'incrément). Doit suivre creerIndexDeclares :
     * $merge exige un index unique sur les champs de « on ».
     */
    void reconstruireChargesPressoir() {
        List<Document> pipeline = List.of(
                new Document("$group", new Document("_id", new Document("pressoirId", "$pressoirId")
                        .append("jour", new Document("$dateToString", new Document("format", "%Y-%m-%d")
                                .append("date", "$dateReception").append("timezone", FuseauMetier.ZONE.getId()))))
                        .append("poidsRecu", new Document("$sum", "$poids"))),
                new Document("$project", new Document("_id", 0)
                        .append("pressoirId", "$_id.pressoirId").append("jour", "$_id.jour").append("poidsRecu", 1)),
                new Document("$merge", new Document("into", "chargesPressoir")
                        .append("on", List.of("pressoirId", "jour"))
                        // Pipeline plutôt que "replace" : seul poidsRecu est recalculé, la capacité
                        // annoncée par le pressoir pour ce jour (capaciteAnnoncee) est conservée.
                        .append("whenMatched", List.of(new Document("$set",
                                new Document("poidsRecu", "$$new.poidsRecu"))))
                        .append("whenNotMatched", "insert")));
        mongoTemplate.getCollection("receptionsPressoir").aggregate(pipeline).toCollection();
    }

    void retirerRecoltesAnnuleesDesTournees() {
        Query annuleesRattachees = new Query(Criteria.where("statut").is("ANNULEE").and("tourneeId").ne(null));
        annuleesRattachees.fields().include("_id");
        List<String> ids = mongoTemplate.find(annuleesRattachees, Document.class, "recoltes").stream()
                .map(d -> d.get("_id") instanceof ObjectId oid ? oid.toHexString() : String.valueOf(d.get("_id")))
                .toList();
        if (ids.isEmpty()) {
            return;
        }
        long tournees = mongoTemplate.updateMulti(
                new Query(Criteria.where("statut").is("PLANIFIEE").and("recolteIds").in(ids)),
                new Update().pullAll("recolteIds", ids.toArray()),
                "tournees").getModifiedCount();
        mongoTemplate.updateMulti(annuleesRattachees, new Update().unset("tourneeId"), "recoltes");
        log.info("{} récolte(s) annulée(s) détachée(s) de leur tournée ({} tournée(s) modifiée(s))", ids.size(), tournees);
    }

    void migrerParcellesEmbarquees() {
        List<Document> vergers = mongoTemplate.find(
                new Query(Criteria.where("parcelles").exists(true)), Document.class, "vergers");
        int nombreParcelles = 0;
        for (Document verger : vergers) {
            Object vergerIdBrut = verger.get("_id");
            String vergerId = vergerIdBrut instanceof ObjectId oid ? oid.toHexString() : String.valueOf(vergerIdBrut);
            List<Document> parcelles = verger.getList("parcelles", Document.class, List.of());
            for (int i = 0; i < parcelles.size(); i++) {
                Document parcelle = new Document(parcelles.get(i));
                // Selon la version qui l'a écrite, l'identifiant embarqué est sous "_id" ou "id".
                Object ancienId = parcelle.remove("id");
                if (parcelle.get("_id") == null) {
                    parcelle.put("_id", ancienId != null ? ancienId : vergerId + "-" + i);
                }
                parcelle.put("vergerId", vergerId);
                parcelle.remove("_class");
                mongoTemplate.getCollection("parcelles").replaceOne(
                        new Document("_id", parcelle.get("_id")), parcelle,
                        new ReplaceOptions().upsert(true));
                nombreParcelles++;
            }
            mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(vergerIdBrut)),
                    new Update().unset("parcelles"), "vergers");
        }
        if (!vergers.isEmpty()) {
            log.info("{} parcelle(s) de {} verger(s) migrée(s) vers la collection parcelles",
                    nombreParcelles, vergers.size());
        }
    }
}
