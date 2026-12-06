package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.ressource.service.RessourceService;
import com.oliveconnect.tournee.dto.AffectationRequest;
import com.oliveconnect.tournee.dto.PlanifierTourneeRequest;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.tournee.service.TourneeService;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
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
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    private RessourceService ressourceService;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void planifier_ressourceDejaMobiliseeCeJourLa_toutEstAnnule() {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolteValidee(agriculteur.getId(), verger.getId());
        Ressource ressource = creerRessource();
        Ressource benne = creerBenne();
        Instant dateTournee = Instant.now();
        creerTourneeConflictuelle(dateTournee, ressource.getId());

        long tourneesAvant = tourneeRepository.count();

        PlanifierTourneeRequest request = new PlanifierTourneeRequest(
                dateTournee,
                "chef-equipe-1",
                List.of(recolte.getId()),
                List.of(
                        new AffectationRequest(ressource.getId(), dateTournee, dateTournee.plusSeconds(3600)),
                        new AffectationRequest(benne.getId(), dateTournee, dateTournee.plusSeconds(3600)))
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

    @Test
    void planifier_disponibiliteCalculeeParJourSelonFuseauMetier() {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolteValidee(agriculteur.getId(), verger.getId());
        Ressource ressource = creerRessource();
        Ressource benne = creerBenne();

        LocalDate demain = LocalDate.now(FuseauMetier.ZONE).plusDays(1);
        Instant dateTournee = demain.atTime(8, 0).atZone(FuseauMetier.ZONE).toInstant();

        PlanifierTourneeRequest request = new PlanifierTourneeRequest(
                dateTournee,
                "chef-equipe-1",
                List.of(recolte.getId()),
                List.of(
                        new AffectationRequest(ressource.getId(), dateTournee, dateTournee.plusSeconds(3600)),
                        new AffectationRequest(benne.getId(), dateTournee, dateTournee.plusSeconds(3600)))
        );

        long notificationsChefAvant = notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc("chef-equipe-1")
                .stream().filter(n -> n.getTypeEvenement().equals("TOURNEE_ASSIGNEE")).count();

        tourneeService.planifier("responsable-1", request);

        assertEquals(notificationsChefAvant + 1, notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc("chef-equipe-1")
                .stream().filter(n -> n.getTypeEvenement().equals("TOURNEE_ASSIGNEE")).count(),
                "le chef d'équipe est notifié de sa nouvelle tournée");
        assertTrue(ressourceService.estDisponible(ressource.getId(), demain.minusDays(1)));
        assertFalse(ressourceService.estDisponible(ressource.getId(), demain));
        assertTrue(ressourceService.estDisponible(ressource.getId(), demain.plusDays(1)));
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
        return vergerRepository.save(verger);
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

    private Ressource creerRessource() {
        Ressource ressource = new Ressource();
        ressource.setType(TypeRessource.TRACTEUR);
        ressource.setLibelle("Tracteur");
        ressource.setStatut(StatutRessource.DISPONIBLE);
        return ressourceRepository.save(ressource);
    }

    /** Toute tournée doit comporter au moins une BENNE (règle métier) : fournie à part du tracteur testé. */
    private Ressource creerBenne() {
        Ressource benne = new Ressource();
        benne.setType(TypeRessource.BENNE);
        benne.setLibelle("Benne");
        benne.setStatut(StatutRessource.DISPONIBLE);
        return ressourceRepository.save(benne);
    }

    /** Une autre tournée PLANIFIEE mobilisant déjà la ressource, à la même date. */
    private void creerTourneeConflictuelle(Instant dateTournee, String ressourceId) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(dateTournee);
        tournee.setResponsableCollecteId("autre-responsable");
        tournee.setChefEquipeId("autre-chef");
        tournee.setStatut(StatutTournee.PLANIFIEE);
        tournee.getRessourcesAffectees().add(
                new AffectationRessource(ressourceId, TypeRessource.TRACTEUR, dateTournee, dateTournee.plusSeconds(3600)));
        tourneeRepository.save(tournee);
    }
}
