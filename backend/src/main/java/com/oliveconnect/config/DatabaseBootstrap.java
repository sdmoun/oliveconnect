package com.oliveconnect.config;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.verger.entity.Verger;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.data.mongodb.core.MongoTemplate;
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
 * 0. migration idempotente des anciens statuts de ressource obsolètes, avant
 *    toute lecture qui échouerait sur une valeur d'enum inconnue ;
 * 1. collections time series (doit précéder tout import, sinon le premier
 *    insert recrée une collection normale) ;
 * 2. suppression idempotente des index obsolètes ;
 * 3. création explicite des index déclarés par annotation (@Indexed,
 *    @CompoundIndex, @GeoSpatialIndexed) — auto-index-creation reste à false :
 *    ce composant en tient lieu, avec un ordre garanti et observable ;
 * 4. validateurs $jsonSchema (diapo 5 et 35 du cours).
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
        creerCollectionsTimeSeries();
        supprimerIndexObsoletes();
        creerIndexDeclares();
        appliquerValidateursSchema();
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
    // 2. Index obsolètes (supprimés lors de l'audit NoSQL : simples devenus
    // redondants ou non utilisés par aucune requête)
    // ------------------------------------------------------------------

    private void supprimerIndexObsoletes() {
        supprimerIndexSiExiste(Recolte.class, "vergerId_1");
        supprimerIndexSiExiste(Recolte.class, "statut_1");
        supprimerIndexSiExiste(AlerteVerger.class, "vergerId_1");
        supprimerIndexSiExiste(Notification.class, "destinataireId_1");
        supprimerIndexSiExiste(Verger.class, "agriculteurId_1");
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
    // 4. Validateurs $jsonSchema (diapo 5 : « Schema-free ≠ sans schéma » ;
    // diapo 35 : syntaxe required/bsonType/properties/enum)
    // ------------------------------------------------------------------

    private void appliquerValidateursSchema() {
        appliquerValidateur("recoltes", schemaRecoltes());
        appliquerValidateur("receptionsPressoir", schemaReceptionsPressoir());
        appliquerValidateur("vergers", schemaVergers());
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
                .append("required", List.of("nom", "agriculteurId", "localisation", "superficie", "statut", "parcelles"))
                .append("properties", new Document()
                        .append("statut", new Document("enum", List.of(
                                "EN_ATTENTE", "MATURITE_OPTIMALE", "EN_COURS_RECOLTE", "RECOLTE", "PROBLEME_SIGNALE")))
                        .append("localisation", new Document("bsonType", "object")
                                .append("required", List.of("type", "coordinates"))
                                .append("properties", new Document()
                                        .append("type", new Document("enum", List.of("Point")))
                                        .append("coordinates", new Document("bsonType", "array")
                                                .append("minItems", 2)
                                                .append("maxItems", 2))))
                        .append("parcelles", new Document("bsonType", "array")
                                .append("minItems", 1)));
    }
}
