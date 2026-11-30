package com.oliveconnect.config;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * L'ancien statut "AFFECTE" n'existe plus dans StatutRessource (la disponibilité
 * se calcule désormais par date, pas par statut global) : un document qui l'a
 * encore ferait échouer toute lecture via l'entité Ressource. La migration doit
 * le corriger au démarrage, et pouvoir être rejouée sans effet (idempotence).
 */
@SpringBootTest
@ActiveProfiles("test")
class MigrationRessourceStatutTest {

    @Autowired
    private DatabaseBootstrap databaseBootstrap;
    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void ressourceAvecAncienStatutAffecte_migreeVersDisponible_etIdempotente() {
        mongoTemplate.getCollection("ressources").insertOne(
                new Document("type", "TRACTEUR")
                        .append("libelle", "Tracteur migré")
                        .append("statut", "AFFECTE"));

        databaseBootstrap.migrerStatutsRessourceObsoletes();
        databaseBootstrap.migrerStatutsRessourceObsoletes();

        Document apres = mongoTemplate.getCollection("ressources")
                .find(new Document("libelle", "Tracteur migré"))
                .first();
        assertNotNull(apres, "le document migré doit toujours exister");
        assertEquals("DISPONIBLE", apres.getString("statut"));
    }
}
