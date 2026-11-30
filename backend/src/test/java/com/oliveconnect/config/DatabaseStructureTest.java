package com.oliveconnect.config;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Vérifie, après démarrage, que DatabaseBootstrap a bien mis en place la
 * structure attendue (index déclarés, collections time series, validateurs).
 */
@SpringBootTest
@ActiveProfiles("test")
class DatabaseStructureTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void vergersAUnIndex2dsphereSurLocalisation() {
        Optional<Document> index = trouverIndexParChamp("vergers", "localisation");
        assertTrue(index.isPresent(), "index sur localisation manquant");
        assertEquals("2dsphere", index.get().get("key", Document.class).get("localisation"));
    }

    @Test
    void utilisateursAUnIndexUniqueSurEmail() {
        Optional<Document> index = trouverIndexParChamp("utilisateurs", "email");
        assertTrue(index.isPresent(), "index sur email manquant");
        assertEquals(Boolean.TRUE, index.get().getBoolean("unique"));
    }

    @Test
    void tourneesAUnIndexCalendrierMultikeySurRessourcesAffectees() {
        boolean existe = listerIndexes("tournees").stream().anyMatch(i -> {
            Document key = i.get("key", Document.class);
            return key.containsKey("ressourcesAffectees.ressourceId") && key.containsKey("dateTournee");
        });
        assertTrue(existe, "index calendrier (ressourcesAffectees.ressourceId + dateTournee) manquant");
    }

    /**
     * Requête « toutes les tournées d'une période sans filtre de statut »
     * (écran « Tournées », cas le plus fréquent) : pas un préfixe de
     * {statut:1, dateTournee:1}, elle a besoin de son propre index simple.
     */
    @Test
    void tourneesAUnIndexSimpleSurDateTournee() {
        boolean existe = listerIndexes("tournees").stream().anyMatch(i -> {
            Document key = i.get("key", Document.class);
            return key.size() == 1 && key.containsKey("dateTournee");
        });
        assertTrue(existe, "index simple {dateTournee: 1} manquant");
    }

    @Test
    void donneesMeteoEtCapteurMaturiteSontDesTimeSeries() {
        assertEquals("timeseries", infosCollection("donneesMeteo").getString("type"));
        assertEquals("timeseries", infosCollection("donneesCapteurMaturite").getString("type"));
    }

    @Test
    void validateursJsonSchemaPresents() {
        assertNotNull(infosCollection("recoltes").get("options", Document.class).get("validator"),
                "validateur recoltes manquant");
        assertNotNull(infosCollection("receptionsPressoir").get("options", Document.class).get("validator"),
                "validateur receptionsPressoir manquant");
        assertNotNull(infosCollection("vergers").get("options", Document.class).get("validator"),
                "validateur vergers manquant");
    }

    private Optional<Document> trouverIndexParChamp(String collection, String champ) {
        return listerIndexes(collection).stream()
                .filter(i -> i.get("key", Document.class).containsKey(champ))
                .findFirst();
    }

    private List<Document> listerIndexes(String collection) {
        return mongoTemplate.getCollection(collection).listIndexes().into(new ArrayList<>());
    }

    private Document infosCollection(String collection) {
        Document infos = mongoTemplate.getDb().listCollections()
                .filter(new Document("name", collection))
                .first();
        assertNotNull(infos, "collection " + collection + " introuvable");
        return infos;
    }
}
