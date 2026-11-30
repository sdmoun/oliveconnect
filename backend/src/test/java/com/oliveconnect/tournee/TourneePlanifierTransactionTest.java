package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.tournee.dto.AffectationRequest;
import com.oliveconnect.tournee.dto.PlanifierTourneeRequest;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.tournee.service.TourneeService;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Vérifie l'atomicité de TourneeService.planifier (@Transactional) : si une écriture
 * échoue en cours de route (ici, une ressource devenue indisponible après la création
 * de la tournée), rien ne doit être persisté — ni la tournée, ni le changement de statut
 * de la récolte, ni la notification déjà envoyée avant l'échec.
 *
 * Les transactions MongoDB exigent un replica set (un mongod standalone les refuse) :
 * ce test utilise Testcontainers (MongoDBContainer gère rs.initiate() lui-même) et exclut
 * l'auto-configuration de l'embedded Mongo (de.flapdoodle, utilisé par le reste de la
 * suite), qui sinon reprendrait la main sur la connexion.
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=de.flapdoodle.embed.mongo.spring.autoconfigure.EmbeddedMongoAutoConfiguration",
        "oliveconnect.import.data-dir=./build/non-existent-test-import-dir"
})
@Testcontainers(disabledWithoutDocker = true)
class TourneePlanifierTransactionTest {

    @Container
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:7.0.5");

    @DynamicPropertySource
    static void proprietesMongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri",
                () -> mongoDBContainer.getReplicaSetUrl("oliveconnect-transaction-test"));
    }

    @Autowired
    private TourneeService tourneeService;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void planifier_ressourceIndisponibleApresCreationTournee_toutEstAnnule() {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolteValidee(agriculteur.getId(), verger.getId());
        Ressource ressourceIndisponible = creerRessourceIndisponible();

        long tourneesAvant = tourneeRepository.count();

        PlanifierTourneeRequest request = new PlanifierTourneeRequest(
                Instant.now(),
                "chef-equipe-1",
                List.of(recolte.getId()),
                List.of(new AffectationRequest(
                        ressourceIndisponible.getId(), Instant.now(), Instant.now().plusSeconds(3600)))
        );

        assertThrows(BusinessRuleException.class,
                () -> tourneeService.planifier("responsable-1", request));

        assertEquals(tourneesAvant, tourneeRepository.count(), "aucune tournée ne doit être persistée");

        Recolte recolteApres = recolteRepository.findById(recolte.getId()).orElseThrow();
        assertEquals(StatutRecolte.VALIDEE, recolteApres.getStatut(), "la récolte doit rester VALIDEE");
        assertNull(recolteApres.getTourneeId(), "la récolte ne doit pas être rattachée à une tournée");

        assertEquals(0, notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(agriculteur.getId()).size(),
                "la notification envoyée avant l'échec doit être annulée");
    }

    private Utilisateur creerAgriculteur() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("agriculteur-" + UUID.randomUUID() + "@test.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(RoleUtilisateur.AGRICULTEUR);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }

    private Verger creerVerger(String agriculteurId) {
        Verger verger = new Verger();
        verger.setNom("Verger de test");
        verger.setAgriculteurId(agriculteurId);
        verger.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        verger.setSuperficie(3.0);
        verger.setStatut(StatutVerger.EN_ATTENTE);
        verger.setDateCreation(Instant.now());
        verger.setParcelles(List.of(creerParcelle()));
        return vergerRepository.save(verger);
    }

    private Parcelle creerParcelle() {
        Parcelle parcelle = new Parcelle();
        parcelle.setId(UUID.randomUUID().toString());
        parcelle.setNom("Parcelle 1");
        parcelle.setSuperficie(1.0);
        parcelle.setNombreArbres(50);
        return parcelle;
    }

    private Recolte creerRecolteValidee(String agriculteurId, String vergerId) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(vergerId);
        recolte.setAgriculteurId(agriculteurId);
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(StatutRecolte.VALIDEE);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(100.0);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private Ressource creerRessourceIndisponible() {
        Ressource ressource = new Ressource();
        ressource.setType(TypeRessource.TRACTEUR);
        ressource.setLibelle("Tracteur indisponible");
        ressource.setStatut(StatutRessource.AFFECTE);
        return ressourceRepository.save(ressource);
    }
}
