package com.oliveconnect.config;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Passage à une capacité journalière : renommage du champ et reconstruction des compteurs du jour. */
@SpringBootTest
@ActiveProfiles("test")
class MigrationCapaciteJournaliereTest {

    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private DatabaseBootstrap databaseBootstrap;

    @Test
    void migration_renommeLaCapacite_etIdempotente() {
        ObjectId id = new ObjectId();
        mongoTemplate.getCollection("pressoirs").insertOne(new Document("_id", id).append("nom", "Ancien")
                .append("capaciteTotale", 5000.0).append("capaciteDisponible", 4200.0));

        databaseBootstrap.migrerCapaciteJournalierePressoirs();
        databaseBootstrap.migrerCapaciteJournalierePressoirs();

        Document pressoir = mongoTemplate.getCollection("pressoirs").find(new Document("_id", id)).first();
        assertEquals(5000.0, pressoir.getDouble("capaciteJournaliere"));
        assertFalse(pressoir.containsKey("capaciteTotale"));
        assertFalse(pressoir.containsKey("capaciteDisponible"));
    }

    @Test
    void reconstruction_sommeParJourAuFuseauTunis_etIdempotente() {
        String pressoirId = new ObjectId().toHexString();
        // 23:30 UTC le 5 décembre = 00:30 le 6 décembre à Tunis : compte pour le 6.
        mongoTemplate.getCollection("receptionsPressoir").insertMany(List.of(
                reception(pressoirId, "2026-12-05T10:00:00Z", 200),
                reception(pressoirId, "2026-12-05T23:30:00Z", 300),
                reception(pressoirId, "2026-12-06T09:00:00Z", 150)));

        databaseBootstrap.reconstruireChargesPressoir();
        databaseBootstrap.reconstruireChargesPressoir();

        assertEquals(200.0, charge(pressoirId, "2026-12-05"));
        assertEquals(450.0, charge(pressoirId, "2026-12-06"));
        assertEquals(2, mongoTemplate.getCollection("chargesPressoir")
                .countDocuments(new Document("pressoirId", pressoirId)), "rejouée, elle ne crée pas de doublon");

        // Une capacité annoncée par le pressoir pour ce jour survit à la reconstruction.
        mongoTemplate.getCollection("chargesPressoir").updateOne(
                new Document("pressoirId", pressoirId).append("jour", "2026-12-06"),
                new Document("$set", new Document("capaciteAnnoncee", 900.0)));
        databaseBootstrap.reconstruireChargesPressoir();
        Document jour6 = mongoTemplate.getCollection("chargesPressoir")
                .find(new Document("pressoirId", pressoirId).append("jour", "2026-12-06")).first();
        assertEquals(900.0, jour6.getDouble("capaciteAnnoncee"));
        assertEquals(450.0, jour6.getDouble("poidsRecu"));
    }

    private double charge(String pressoirId, String jour) {
        return mongoTemplate.getCollection("chargesPressoir")
                .find(new Document("pressoirId", pressoirId).append("jour", jour)).first().getDouble("poidsRecu");
    }

    private static Document reception(String pressoirId, String date, double poids) {
        return new Document("pressoirId", pressoirId).append("tourneeId", "t").append("benneRessourceId", "b")
                .append("poids", poids).append("qualite", "EXTRA").append("dateReception", Date.from(Instant.parse(date)));
    }
}
