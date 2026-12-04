package com.oliveconnect.config;

import com.mongodb.client.model.IndexOptions;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reproduit le crash au démarrage observé sur une base existante : l'ancienne
 * @GeoSpatialIndexed créait un index 2dsphere nommé différemment (ex. le nom
 * auto-généré par Mongo, "localisation_2dsphere") de celui que
 * DatabaseBootstrap tente désormais de créer explicitement ("localisation").
 * MongoDB refuse un second index identique sous un autre nom
 * (IndexOptionsConflict) : le démarrage ne doit pas planter pour autant.
 */
@SpringBootTest
@ActiveProfiles("test")
class IndexGeospatialConflitNomTest {

    @Autowired
    private DatabaseBootstrap databaseBootstrap;
    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void indexDejaPresentSousUnAutreNom_neBloquePasLeDemarrage_etIndexResteOperationnel() {
        String collection = "test-geo-" + UUID.randomUUID();
        mongoTemplate.getCollection(collection).createIndex(
                new Document("localisation", "2dsphere"),
                new IndexOptions().name("localisation_2dsphere"));

        assertDoesNotThrow(() -> databaseBootstrap.creerIndexGeospatial(collection, "localisation"));

        Document indexExistant = StreamSupport
                .stream(mongoTemplate.getCollection(collection).listIndexes().spliterator(), false)
                .filter(index -> "localisation_2dsphere".equals(index.getString("name")))
                .findFirst()
                .orElse(null);
        assertNotNull(indexExistant, "l'index existant (ancien nom) doit être conservé, pas supprimé");

        boolean index2dsphereSurLocalisation = StreamSupport
                .stream(mongoTemplate.getCollection(collection).listIndexes().spliterator(), false)
                .anyMatch(index -> "2dsphere".equals(index.get("key", Document.class).get("localisation")));
        assertTrue(index2dsphereSurLocalisation, "un index 2dsphere sur localisation doit toujours exister");
    }
}
