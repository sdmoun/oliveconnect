package com.oliveconnect.config;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Vérifie que les validateurs $jsonSchema (SchemaValidationConfig), appliqués avec
 * validationAction "error", refusent bien un document invalide à l'écriture
 * (diapo 5 : « Contrôlable » ; diapo 35 : syntaxe required/bsonType/properties).
 */
@SpringBootTest
@ActiveProfiles("test")
class SchemaValidationIntegrationTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void recolteAvecStatutInconnuEstRefusee() {
        Document recolte = new Document()
                .append("vergerId", "verger-1")
                .append("agriculteurId", "agriculteur-1")
                .append("type", "PLANIFIEE")
                .append("statut", "STATUT_INCONNU")
                .append("dateSouhaitee", Instant.now())
                .append("quantiteEstimee", 100.0);

        assertThrows(DataIntegrityViolationException.class,
                () -> mongoTemplate.insert(recolte, "recoltes"));
    }

    @Test
    void receptionPressoirAvecPoidsNegatifEstRefusee() {
        Document reception = new Document()
                .append("tourneeId", "tournee-1")
                .append("pressoirId", "pressoir-1")
                .append("benneRessourceId", "benne-1")
                .append("poids", -5.0)
                .append("qualite", "EXTRA")
                .append("dateReception", Instant.now());

        assertThrows(DataIntegrityViolationException.class,
                () -> mongoTemplate.insert(reception, "receptionsPressoir"));
    }

    @Test
    void vergerAvecLocalisationSansCoordinatesEstRefuse() {
        Document verger = new Document()
                .append("nom", "Verger de test")
                .append("agriculteurId", "agriculteur-1")
                .append("localisation", new Document("type", "Point"))
                .append("superficie", 2.5)
                .append("statut", "EN_ATTENTE");

        assertThrows(DataIntegrityViolationException.class,
                () -> mongoTemplate.insert(verger, "vergers"));
    }
}
