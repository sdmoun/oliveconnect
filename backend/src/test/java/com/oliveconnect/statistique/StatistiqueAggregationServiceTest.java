package com.oliveconnect.statistique;

import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.statistique.entity.TypeStatistique;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StatistiqueAggregationServiceTest {

    private static final DateTimeFormatter PERIODE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM")
            .withZone(FuseauMetier.ZONE);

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
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;

    @Test
    void recalculer_recolteTerminee_rendementCalculePourLeVerger() {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(agriculteur.getId(), 2.0);
        Tournee tournee = creerTourneeTerminee();
        Recolte recolte = creerRecolteTerminee(agriculteur.getId(), verger.getId(), tournee.getId(), 50.0);

        statistiqueAggregationService.recalculer();

        String periode = PERIODE_FORMAT.format(Instant.now());
        StatistiqueAgregee stat = statistiqueAgregeeRepository.findByTypeAndCibleIdAndPeriode(TypeStatistique.VERGER, verger.getId(), periode)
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
        Optional<StatistiqueAgregee> stat = statistiqueAgregeeRepository.findByTypeAndCibleIdAndPeriode(TypeStatistique.VERGER, verger.getId(), periode);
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
                .findByTypeAndCibleIdAndPeriode(TypeStatistique.GLOBAL, StatistiqueAgregee.CIBLE_GLOBALE, periode)
                .orElseThrow(() -> new AssertionError("La statistique globale des pressoirs doit toujours être recalculée"));

        assertTrue(stat.getTauxRemplissageBennes() == null,
                "une réception du mois précédent ne doit pas alimenter le taux de remplissage de la période courante");
    }

    /**
     * Vue du responsable du pressoir : seulement son pressoir (pas de vergers), avec
     * kg reçus, qualité, utilisation de la capacité, le mois précédent pour l'écart
     * et une tendance de 6 mois.
     */
    @Test
    void tableauDeBord_responsablePressoir_vueDeSonPressoir_avecMoisPrecedentEtTendance() throws Exception {
        Ressource benne = creerBenne(500.0);
        ReceptionPressoir ceMois = creerReception(benne.getId(), 250.0);
        String pressoirId = ceMois.getPressoirId();
        ReceptionPressoir ceMoisLampante = creerReceptionSur(pressoirId, benne.getId(), 100.0, QualiteOlive.LAMPANTE);
        ReceptionPressoir moisPrecedent = creerReceptionSur(pressoirId, benne.getId(), 400.0, QualiteOlive.COURANTE);
        reculerDateReception(moisPrecedent.getId(), milieuDuMoisPrecedent());

        statistiqueAggregationService.recalculer();

        String periode = PERIODE_FORMAT.format(Instant.now());
        mockMvc.perform(get("/api/statistiques").param("periode", periode)
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_PRESSOIR, pressoirId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vue").value("PRESSOIR"))
                .andExpect(jsonPath("$.indicateurs.poidsRecu").value(350.0))
                .andExpect(jsonPath("$.indicateurs.nbBennes").value(2))
                .andExpect(jsonPath("$.indicateurs.repartitionQualite.EXTRA").value(250.0))
                .andExpect(jsonPath("$.indicateurs.repartitionQualite.LAMPANTE").value(100.0))
                .andExpect(jsonPath("$.precedent.poidsRecu").value(400.0))
                .andExpect(jsonPath("$.tendance.length()").value(6))
                .andExpect(jsonPath("$.tendance[5].poidsRecu").value(350.0))
                .andExpect(jsonPath("$.tendance[4].poidsRecu").value(400.0))
                .andExpect(jsonPath("$.pressoirs.length()").value(1))
                .andExpect(jsonPath("$.pressoirs[0].pressoirId").value(pressoirId))
                .andExpect(jsonPath("$.vergers.length()").value(0));
        assertTrue(ceMoisLampante.getId() != null);
    }

    @Test
    void tableauDeBord_responsableCollecte_vueGlobaleAvecClassementDesVergers() throws Exception {
        Utilisateur agriculteur = creerAgriculteur();
        Verger petit = creerVerger(agriculteur.getId(), 1.0);
        Verger grand = creerVerger(agriculteur.getId(), 2.0);
        Tournee tournee = creerTourneeTerminee();
        creerRecolteTerminee(agriculteur.getId(), petit.getId(), tournee.getId(), 30.0);
        creerRecolteTerminee(agriculteur.getId(), grand.getId(), tournee.getId(), 90.0);

        statistiqueAggregationService.recalculer();

        String json = mockMvc.perform(get("/api/statistiques")
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vue").value("GLOBALE"))
                .andExpect(jsonPath("$.indicateurs.quantiteRecoltee").isNumber())
                .andReturn().getResponse().getContentAsString();
        int iGrand = json.indexOf(grand.getNom());
        int iPetit = json.indexOf(petit.getNom());
        assertTrue(iGrand > 0 && iPetit > iGrand, "vergers classés du plus récolté au moins récolté");
    }

    /** Rattrapage : un mois passé jamais calculé par le job l'est au démarrage. */
    @Test
    void recalculerTousLesMois_calculeLesMoisPasses() {
        Ressource benne = creerBenne(500.0);
        ReceptionPressoir ancienne = creerReception(benne.getId(), 120.0);
        Instant ilYaTroisMois = YearMonth.now(FuseauMetier.ZONE).minusMonths(3).atDay(10)
                .atStartOfDay(FuseauMetier.ZONE).toInstant();
        reculerDateReception(ancienne.getId(), ilYaTroisMois);

        statistiqueAggregationService.recalculerTousLesMois();

        StatistiqueAgregee stat = statistiqueAgregeeRepository.findByTypeAndCibleIdAndPeriode(TypeStatistique.PRESSOIR,
                ancienne.getPressoirId(), PERIODE_FORMAT.format(ilYaTroisMois)).orElseThrow();
        assertEquals(120.0, stat.getPoidsRecu());
        assertTrue(stat.getCapaciteCumulee() > 0, "capacité offerte sur les jours du mois");
    }

    /** Un verger dont la récolte quitte le mois disparaît du mois au recalcul suivant. */
    @Test
    void recalculerPeriode_supprimeLesStatistiquesDevenuesSansObjet() {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(agriculteur.getId(), 1.0);
        Recolte recolte = creerRecolteTerminee(agriculteur.getId(), verger.getId(), creerTourneeTerminee().getId(), 10.0);
        String periode = PERIODE_FORMAT.format(Instant.now());
        statistiqueAggregationService.recalculerPeriode(periode);
        assertTrue(statistiqueAgregeeRepository.findByTypeAndCibleIdAndPeriode(TypeStatistique.VERGER, verger.getId(), periode).isPresent());

        reculerDateModification(recolte.getId(), milieuDuMoisPrecedent());
        statistiqueAggregationService.recalculerPeriode(periode);

        assertTrue(statistiqueAgregeeRepository.findByTypeAndCibleIdAndPeriode(TypeStatistique.VERGER, verger.getId(), periode).isEmpty());
    }

    @Test
    void recalculerManuellement_reserveAlAdministrateur() throws Exception {
        mockMvc.perform(post("/api/statistiques/recalculer")
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/statistiques/recalculer").param("periode", "2026-11")
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR, null))))
                .andExpect(status().isOk());
    }

    private ReceptionPressoir creerReceptionSur(String pressoirId, String benneId, double poids, QualiteOlive qualite) {
        ReceptionPressoir reception = new ReceptionPressoir();
        reception.setPressoirId(pressoirId);
        reception.setTourneeId("tournee-" + UUID.randomUUID());
        reception.setBenneRessourceId(benneId);
        reception.setPoids(poids);
        reception.setQualite(qualite);
        return receptionPressoirRepository.save(reception);
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role, String pressoirId) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("u-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(role);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        ProfilUtilisateur profil = new ProfilUtilisateur();
        profil.setPressoirId(pressoirId);
        utilisateur.setProfil(profil);
        return utilisateurRepository.save(utilisateur);
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }

    /** Date "sûre" au milieu du mois précédent (jamais à cheval sur une borne de mois). */
    private Instant milieuDuMoisPrecedent() {
        return YearMonth.now(FuseauMetier.ZONE).minusMonths(1).atDay(15)
                .atStartOfDay(FuseauMetier.ZONE).toInstant();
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
        pressoir.setCapaciteJournaliere(1000.0);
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
