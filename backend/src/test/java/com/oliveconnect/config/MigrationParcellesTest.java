package com.oliveconnect.config;

import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.repository.ParcelleRepository;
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

/**
 * Un verger créé avant le passage des parcelles en collection séparée porte
 * encore un tableau parcelles embarqué : la migration doit le déplacer dans
 * la collection parcelles (avec vergerId) et retirer le tableau du verger,
 * sans dupliquer quoi que ce soit si elle est rejouée.
 */
@SpringBootTest
@ActiveProfiles("test")
class MigrationParcellesTest {

    @Autowired
    private DatabaseBootstrap databaseBootstrap;
    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private ParcelleRepository parcelleRepository;

    @Test
    void migration_parcellesEmbarquees_deplaceesEtIdempotente() {
        ObjectId vergerId = new ObjectId();
        mongoTemplate.getCollection("vergers").withDocumentClass(Document.class).insertOne(
                new Document("_id", vergerId)
                        .append("nom", "Ancien verger")
                        .append("agriculteurId", "agri-ancien")
                        .append("localisation", new Document("type", "Point").append("coordinates", List.of(10.5, 34.7)))
                        .append("superficie", 5.0)
                        .append("statut", "EN_ATTENTE")
                        .append("dateCreation", new Date())
                        .append("parcelles", List.of(
                                new Document("_id", "ancienne-p1").append("nom", "P1").append("superficie", 2.0)
                                        .append("nombreArbres", 30),
                                new Document("nom", "P2").append("superficie", 1.0).append("nombreArbres", 20))));

        databaseBootstrap.migrerParcellesEmbarquees();
        databaseBootstrap.migrerParcellesEmbarquees();

        List<Parcelle> parcelles = parcelleRepository.findByVergerIdOrderByNomAsc(vergerId.toHexString());
        assertEquals(2, parcelles.size(), "rejouer la migration ne doit pas dupliquer les parcelles");
        assertEquals("ancienne-p1", parcelles.get(0).getId());
        Document vergerBrut = mongoTemplate.getCollection("vergers").find(new Document("_id", vergerId)).first();
        assertFalse(vergerBrut.containsKey("parcelles"));
    }

}
