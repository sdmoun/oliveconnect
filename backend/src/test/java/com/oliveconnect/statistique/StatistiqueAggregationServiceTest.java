package com.oliveconnect.statistique;

import com.oliveconnect.common.enums.QualiteOlive;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.entity.ReceptionPressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.pressoir.repository.ReceptionPressoirRepository;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import com.oliveconnect.statistique.repository.StatistiqueAgregeeRepository;
import com.oliveconnect.statistique.service.StatistiqueAggregationService;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les références (vergerId, tourneeId, benneRessourceId) sont des String côté
 * entité (04-api-persistance.md : pas de @DBRef), mais le _id des collections
 * référencées reste un ObjectId Mongo natif — un $lookup brut sans conversion
 * ne matche donc jamais (règle vérifiée ici, pour ne pas la régresser).
 */
@SpringBootTest
@ActiveProfiles("test")
class StatistiqueAggregationServiceTest {

    private static final DateTimeFormatter PERIODE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM")
            .withZone(ZoneId.systemDefault());

    @Autowired
    private StatistiqueAggregationService statistiqueAggregationService;
    @Autowired
    private StatistiqueAgregeeRepository statistiqueAgregeeRepository;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private PressoirRepository pressoirRepository;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private ReceptionPressoirRepository receptionPressoirRepository;
    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void recalculer_recolteTerminee_rendementCalculePourLeVerger() {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(agriculteur.getId(), 2.0);
        Tournee tournee = creerTourneeTerminee();
        Recolte recolte = creerRecolteTerminee(agriculteur.getId(), verger.getId(), tournee.getId(), 50.0);

        statistiqueAggregationService.recalculer();

        String periode = PERIODE_FORMAT.format(Instant.now());
        StatistiqueAgregee stat = statistiqueAgregeeRepository.findByVergerIdAndPeriode(verger.getId(), periode)
                .orElseThrow(() -> new AssertionError(
                        "Aucune statistique trouvée pour le verger " + verger.getId() + " — le $lookup a dû échouer"));

        assertTrue(stat.getRendementMoyen() != null, "rendementMoyen ne doit pas être null");
        assertEquals(25.0, stat.getRendementMoyen(), 0.001, "50 kg / 2.0 ha = 25 kg/ha");
        assertEquals(recolte.getStatut(), StatutRecolte.TERMINEE);
    }

    /**
     * Même bug que celui noté pour le taux de remplissage des bennes
     * (docs/A_FAIRE.md) : sans borne sur dateModification, le rendement
     * moyennerait tout l'historique à chaque exécution, sous l'étiquette de la
     * période courante — une récolte terminée le mois précédent ne doit donc pas
     * alimenter la période en cours.
     */
    @Test
    void recalculer_recolteTermineeLeMoisPrecedent_nestPasCompteeDansLaPeriodeCourante() {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(agriculteur.getId(), 2.0);
        Tournee tournee = creerTourneeTerminee();
        Recolte recolte = creerRecolteTerminee(agriculteur.getId(), verger.getId(), tournee.getId(), 50.0);
        reculerDateModification(recolte.getId(), milieuDuMoisPrecedent());

        statistiqueAggregationService.recalculer();

        String periode = PERIODE_FORMAT.format(Instant.now());
        Optional<StatistiqueAgregee> stat = statistiqueAgregeeRepository.findByVergerIdAndPeriode(verger.getId(), periode);
        assertTrue(stat.isEmpty(),
                "une récolte terminée le mois précédent ne doit produire aucune statistique pour la période courante");
    }

    /** Même principe que ci-dessus, pour le taux de remplissage des bennes (docs/A_FAIRE.md). */
    @Test
    void recalculer_receptionPressoirDuMoisPrecedent_nestPasCompteeDansLeTauxDeLaPeriodeCourante() {
        Ressource benne = creerBenne(500.0);
        ReceptionPressoir reception = creerReception(benne.getId(), 250.0);
        reculerDateReception(reception.getId(), milieuDuMoisPrecedent());

        statistiqueAggregationService.recalculer();

        String periode = PERIODE_FORMAT.format(Instant.now());
        StatistiqueAgregee stat = statistiqueAgregeeRepository
                .findByVergerIdAndPeriode(StatistiqueAgregee.GLOBAL_PRESSOIRS, periode)
                .orElseThrow(() -> new AssertionError("La statistique globale des pressoirs doit toujours être recalculée"));

        assertTrue(stat.getTauxRemplissageBennes() == null,
                "une réception du mois précédent ne doit pas alimenter le taux de remplissage de la période courante");
    }

    /** Date "sûre" au milieu du mois précédent (jamais à cheval sur une borne de mois). */
    private Instant milieuDuMoisPrecedent() {
        return YearMonth.now(ZoneId.systemDefault()).minusMonths(1).atDay(15)
                .atStartOfDay(ZoneId.systemDefault()).toInstant();
    }

    /** dateModification est @LastModifiedDate : save() l'écrase toujours, d'où cette écriture brute après coup. */
    private void reculerDateModification(String recolteId, Instant date) {
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(recolteId)),
                new Update().set("dateModification", date), Recolte.class);
    }

    /** dateReception est @CreatedDate : même raisonnement que reculerDateModification ci-dessus. */
    private void reculerDateReception(String receptionId, Instant date) {
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(receptionId)),
                new Update().set("dateReception", date), ReceptionPressoir.class);
    }

    private Ressource creerBenne(double capaciteKg) {
        Ressource ressource = new Ressource();
        ressource.setType(TypeRessource.BENNE);
        ressource.setLibelle("Benne-" + UUID.randomUUID());
        ressource.setAttributsSpecifiques(Map.of("capaciteKg", capaciteKg));
        return ressourceRepository.save(ressource);
    }

    private ReceptionPressoir creerReception(String benneId, double poids) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom("Pressoir-" + UUID.randomUUID());
        pressoir.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        pressoir.setCapaciteTotale(1000.0);
        pressoir.setCapaciteDisponible(1000.0);
        Pressoir pressoirSauvegarde = pressoirRepository.save(pressoir);

        ReceptionPressoir reception = new ReceptionPressoir();
        reception.setPressoirId(pressoirSauvegarde.getId());
        reception.setTourneeId("tournee-" + UUID.randomUUID());
        reception.setBenneRessourceId(benneId);
        reception.setPoids(poids);
        reception.setQualite(QualiteOlive.EXTRA);
        return receptionPressoirRepository.save(reception);
    }

    private Utilisateur creerAgriculteur() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("agriculteur-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(RoleUtilisateur.AGRICULTEUR);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }

    private Verger creerVerger(String agriculteurId, double superficie) {
        Verger verger = new Verger();
        verger.setNom("Verger-" + UUID.randomUUID());
        verger.setAgriculteurId(agriculteurId);
        verger.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        verger.setSuperficie(superficie);
        verger.setStatut(StatutVerger.RECOLTE);
        verger.setDateCreation(Instant.now());
        Parcelle parcelle = new Parcelle();
        parcelle.setId(UUID.randomUUID().toString());
        parcelle.setNom("Parcelle 1");
        parcelle.setSuperficie(superficie);
        parcelle.setNombreArbres(50);
        verger.setParcelles(List.of(parcelle));
        return vergerRepository.save(verger);
    }

    private Tournee creerTourneeTerminee() {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setStatut(StatutTournee.TERMINEE);
        tournee.setDateDebut(Instant.now());
        tournee.setDateFin(Instant.now());
        return tourneeRepository.save(tournee);
    }

    private Recolte creerRecolteTerminee(String agriculteurId, String vergerId, String tourneeId, double quantite) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(vergerId);
        recolte.setAgriculteurId(agriculteurId);
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(StatutRecolte.TERMINEE);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(quantite);
        recolte.setQuantiteRecoltee(quantite);
        recolte.setTourneeId(tourneeId);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }
}
