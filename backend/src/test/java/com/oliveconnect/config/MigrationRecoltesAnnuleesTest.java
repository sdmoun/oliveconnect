package com.oliveconnect.config;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest
@ActiveProfiles("test")
class MigrationRecoltesAnnuleesTest {

    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private DatabaseBootstrap databaseBootstrap;

    @Test
    void migration_detacheLesRecoltesAnnulees_etIdempotente() {
        ObjectId tourneeId = new ObjectId();
        ObjectId annulee = new ObjectId();
        ObjectId active = new ObjectId();
        mongoTemplate.getCollection("tournees").insertOne(new Document("_id", tourneeId)
                .append("statut", "PLANIFIEE").append("dateTournee", new Date())
                .append("recolteIds", List.of(annulee.toHexString(), active.toHexString())));
        mongoTemplate.getCollection("recoltes").insertMany(List.of(
                recolte(annulee, "ANNULEE", tourneeId), recolte(active, "PLANIFIEE", tourneeId)));

        databaseBootstrap.retirerRecoltesAnnuleesDesTournees();
        databaseBootstrap.retirerRecoltesAnnuleesDesTournees();

        Document tournee = mongoTemplate.getCollection("tournees").find(new Document("_id", tourneeId)).first();
        assertEquals(List.of(active.toHexString()), tournee.getList("recolteIds", String.class));
        Document recolteAnnulee = mongoTemplate.getCollection("recoltes").find(new Document("_id", annulee)).first();
        assertFalse(recolteAnnulee.containsKey("tourneeId"));
        Document recolteActive = mongoTemplate.getCollection("recoltes").find(new Document("_id", active)).first();
        assertEquals(tourneeId.toHexString(), recolteActive.getString("tourneeId"));
    }

    private static Document recolte(ObjectId id, String statut, ObjectId tourneeId) {
        return new Document("_id", id).append("statut", statut).append("tourneeId", tourneeId.toHexString())
                .append("vergerId", "v").append("agriculteurId", "a").append("type", "PLANIFIEE")
                .append("dateSouhaitee", new Date()).append("quantiteEstimee", 10.0);
    }
}
