package com.oliveconnect.config;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Avant que l'import devienne idempotent, chaque passage réinsérait les mêmes
 * relevés (même vergerId + date) dans donneesMeteo/donneesCapteurMaturite.
 * La migration au démarrage doit nettoyer ces doublons préexistants, et
 * pouvoir être rejouée sans effet une fois les doublons éliminés.
 */
@SpringBootTest
@ActiveProfiles("test")
class NettoyageDoublonsMesuresTest {

    @Autowired
    private DatabaseBootstrap databaseBootstrap;
    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void doublonsMeteo_memeVergerIdEtDate_unSeulConserve_etIdempotent() {
        String vergerId = "verger-doublon-" + UUID.randomUUID();
        Date date = Date.from(Instant.parse("2026-01-01T06:00:00Z"));
        for (int i = 0; i < 3; i++) {
            mongoTemplate.getCollection("donneesMeteo").insertOne(
                    new Document("vergerId", vergerId)
                            .append("date", date)
                            .append("temperature", 18.0)
                            .append("pluviometrieMm", 0.0)
                            .append("humidite", 50.0));
        }

        databaseBootstrap.nettoyerDoublonsMesures();
        databaseBootstrap.nettoyerDoublonsMesures();

        long restants = mongoTemplate.getCollection("donneesMeteo")
                .countDocuments(new Document("vergerId", vergerId));
        assertEquals(1, restants, "un seul relevé doit subsister pour ce vergerId + date");
    }
}
