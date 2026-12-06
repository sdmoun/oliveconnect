package com.oliveconnect.alerte;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.alerte.entity.VergerSnapshot;
import com.oliveconnect.alerte.repository.AlerteVergerRepository;
import com.oliveconnect.alerte.service.AlerteVergerService;
import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * File de traitement des alertes (point 2 de la session du 04/12) : ordre
 * d'affichage (NOUVELLE d'abord, puis les plus récentes) et notification de
 * l'agriculteur uniquement sur une décision finale (TRAITEE/IGNOREE — jamais
 * EN_COURS_TRAITEMENT, simple prise en charge). Voir AlerteRecoltesEnAttenteTest
 * pour la proposition de validation des récoltes sur une alerte MATURITE_OPTIMALE.
 */
@SpringBootTest
@ActiveProfiles("test")
class AlerteVergerServiceTest {

    @Autowired
    private AlerteVergerService alerteService;
    @Autowired
    private AlerteVergerRepository alerteRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * dateSignalement est @CreatedDate (auditing Mongo) : un save() écrase toujours
     * toute valeur posée avant l'insertion, donc on recule la date après coup par une
     * écriture brute (updateFirst, hors cycle d'audit) pour fabriquer une alerte
     * "ancienne" malgré tout.
     */
    private void reculerDateSignalement(String id, Instant date) {
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(id)),
                new Update().set("dateSignalement", date), AlerteVerger.class);
    }

    @Test
    void findAllPourFile_nouvellesEnPremierPuisLesPlusRecentes() {
        AlerteVerger ancienneNouvelle = creerAlerte(StatutAlerte.NOUVELLE);
        reculerDateSignalement(ancienneNouvelle.getId(), Instant.now().minus(2, ChronoUnit.DAYS));
        AlerteVerger traiteeRecente = creerAlerte(StatutAlerte.TRAITEE);
        AlerteVerger nouvelleRecente = creerAlerte(StatutAlerte.NOUVELLE);

        List<AlerteVerger> file = alerteService.findAllPourFile();
        List<String> ids = file.stream().map(AlerteVerger::getId).toList();

        int indexNouvelleRecente = ids.indexOf(nouvelleRecente.getId());
        int indexAncienneNouvelle = ids.indexOf(ancienneNouvelle.getId());
        int indexTraitee = ids.indexOf(traiteeRecente.getId());

        assertTrue(indexNouvelleRecente < indexAncienneNouvelle,
                "parmi les NOUVELLE, la plus récente doit passer avant la plus ancienne");
        assertTrue(indexAncienneNouvelle < indexTraitee,
                "une NOUVELLE doit toujours passer avant une alerte déjà traitée, même plus ancienne");
    }

    @Test
    void traiter_versEnCoursDeTraitement_aucuneNotification() {
        AlerteVerger alerte = creerAlerte(StatutAlerte.NOUVELLE);

        alerteService.traiter(alerte.getId(), "responsable-1", StatutAlerte.EN_COURS_TRAITEMENT);

        assertEquals(0, notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(alerte.getAgriculteurId()).size(),
                "une simple prise en charge ne doit pas notifier l'agriculteur");
    }

    @Test
    void traiter_versTraitee_notifieLAgriculteur() {
        AlerteVerger alerte = creerAlerte(StatutAlerte.NOUVELLE);

        alerteService.traiter(alerte.getId(), "responsable-1", StatutAlerte.TRAITEE);

        assertEquals(1, notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(alerte.getAgriculteurId()).size(),
                "une décision finale (TRAITEE) doit notifier l'agriculteur");
        String message = notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(alerte.getAgriculteurId())
                .get(0).getMessage();
        assertTrue(message.endsWith("a été traité"), "statut en français, pas la valeur brute de l'enum : " + message);
    }

    @Test
    void traiter_versIgnoree_notifieLAgriculteur() {
        AlerteVerger alerte = creerAlerte(StatutAlerte.NOUVELLE);

        alerteService.traiter(alerte.getId(), "responsable-1", StatutAlerte.IGNOREE);

        assertEquals(1, notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(alerte.getAgriculteurId()).size(),
                "une décision finale (IGNOREE) doit aussi notifier l'agriculteur");
        String message = notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(alerte.getAgriculteurId())
                .get(0).getMessage();
        assertTrue(message.endsWith("a été ignoré"), "statut en français, pas la valeur brute de l'enum : " + message);
    }

    private AlerteVerger creerAlerte(StatutAlerte statut) {
        AlerteVerger alerte = new AlerteVerger();
        alerte.setVergerId("verger-" + UUID.randomUUID());
        alerte.setVergerSnapshot(new VergerSnapshot("Verger test", new GeoJsonPoint(10.5, 34.7)));
        alerte.setAgriculteurId("agriculteur-" + UUID.randomUUID());
        alerte.setType(TypeAlerte.RAVAGEUR);
        alerte.setDescription("desc");
        alerte.setGeolocalisation(new GeoJsonPoint(10.5, 34.7));
        alerte.setStatut(statut);
        return alerteRepository.save(alerte);
    }
}
