package com.oliveconnect.alerte;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.alerte.entity.VergerSnapshot;
import com.oliveconnect.alerte.repository.AlerteVergerRepository;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/alertes/solutions et POST /api/alertes/{id}/inviter-declaration. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AlerteSolutionsTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private AlerteVergerRepository alerteRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private Utilisateur responsable;
    private Utilisateur agriculteur;
    private Verger verger;

    @BeforeEach
    void setUp() {
        responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        agriculteur.setTelephone("+216 20 000 000");
        agriculteur = utilisateurRepository.save(agriculteur);
        verger = creerVerger();
    }

    @Test
    void maturite_avecDemande_proposeDeValiderPuisPlanifier() throws Exception {
        AlerteVerger alerte = creerAlerte(TypeAlerte.MATURITE_OPTIMALE, StatutAlerte.NOUVELLE);
        Recolte demande = creerRecolte(StatutRecolte.DEMANDEE, null);

        JsonNode solution = solutionDe(alerte).orElseThrow();
        assertEquals("Planifier la récolte", solution.get("titre").asText());
        assertTrue(solution.get("recommandation").asText().contains("validez-la"));
        assertFalse(solution.get("inviterDeclaration").asBoolean());
        assertEquals(demande.getId(), solution.get("recoltes").get(0).get("id").asText());
        assertEquals("+216 20 000 000", solution.get("agriculteurTelephone").asText());
    }

    @Test
    void maturite_sansDemande_inviterLAgriculteur() throws Exception {
        AlerteVerger alerte = creerAlerte(TypeAlerte.MATURITE_OPTIMALE, StatutAlerte.NOUVELLE);

        assertTrue(solutionDe(alerte).orElseThrow().get("inviterDeclaration").asBoolean());

        mockMvc.perform(post("/api/alertes/{id}/inviter-declaration", alerte.getId())
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk());

        List<Notification> recues = notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(agriculteur.getId());
        assertEquals("INVITATION_RECOLTE", recues.get(0).getTypeEvenement());
        assertTrue(recues.get(0).getMessage().contains("« " + verger.getNom() + " »"));
        assertEquals(StatutAlerte.EN_COURS_TRAITEMENT,
                alerteRepository.findById(alerte.getId()).orElseThrow().getStatut(), "alerte prise en charge");
    }

    @Test
    void pluie_tourneeImminente_proposeDeReporter() throws Exception {
        AlerteVerger alerte = creerAlerte(TypeAlerte.PLUIE, StatutAlerte.NOUVELLE);
        Tournee demain = creerTournee(Instant.now().plus(1, ChronoUnit.DAYS));
        Recolte planifiee = creerRecolte(StatutRecolte.PLANIFIEE, demain.getId());

        JsonNode solution = solutionDe(alerte).orElseThrow();
        assertEquals("Reporter la récolte", solution.get("titre").asText());
        assertTrue(solution.get("recommandation").asText().contains("modifiez-la"), solution.get("recommandation").asText());
        JsonNode recolte = solution.get("recoltes").get(0);
        assertEquals(planifiee.getId(), recolte.get("id").asText());
        assertEquals(demain.getId(), recolte.get("tourneeId").asText());
        assertFalse(recolte.get("dateTournee").isNull());
    }

    @Test
    void pluie_tourneeLointaine_rienAReporter() throws Exception {
        AlerteVerger alerte = creerAlerte(TypeAlerte.PLUIE, StatutAlerte.NOUVELLE);
        Tournee plusTard = creerTournee(Instant.now().plus(10, ChronoUnit.DAYS));
        creerRecolte(StatutRecolte.PLANIFIEE, plusTard.getId());

        assertTrue(solutionDe(alerte).orElseThrow().get("recommandation").asText().contains("rien à reporter"));
    }

    @Test
    void ravageur_recolteAnticipee_etAlerteCloturee_sansSolution() throws Exception {
        AlerteVerger ravageur = creerAlerte(TypeAlerte.RAVAGEUR, StatutAlerte.EN_COURS_TRAITEMENT);
        AlerteVerger traitee = creerAlerte(TypeAlerte.AUTRE, StatutAlerte.TRAITEE);

        assertEquals("Récolte anticipée", solutionDe(ravageur).orElseThrow().get("titre").asText());
        assertTrue(solutionDe(traitee).isEmpty(), "une alerte clôturée n'a plus de solution proposée");
    }

    @Test
    void agriculteur_interdit() throws Exception {
        mockMvc.perform(get("/api/alertes/solutions").header("Authorization", "Bearer " + token(agriculteur)))
                .andExpect(status().isForbidden());
    }

    private Optional<JsonNode> solutionDe(AlerteVerger alerte) throws Exception {
        String corps = mockMvc.perform(get("/api/alertes/solutions")
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return StreamSupport.stream(objectMapper.readTree(corps).spliterator(), false)
                .filter(s -> s.get("alerteId").asText().equals(alerte.getId()))
                .findFirst();
    }

    private AlerteVerger creerAlerte(TypeAlerte type, StatutAlerte statut) {
        AlerteVerger alerte = new AlerteVerger();
        alerte.setVergerId(verger.getId());
        alerte.setVergerSnapshot(new VergerSnapshot(verger.getNom(), verger.getLocalisation()));
        alerte.setAgriculteurId(agriculteur.getId());
        alerte.setType(type);
        alerte.setDescription("Observation terrain");
        alerte.setGeolocalisation(new GeoJsonPoint(10.5, 34.7));
        alerte.setStatut(statut);
        alerte.setDateSignalement(Instant.now());
        return alerteRepository.save(alerte);
    }

    private Tournee creerTournee(Instant date) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(date);
        tournee.setStatut(StatutTournee.PLANIFIEE);
        tournee.setRecolteIds(new ArrayList<>());
        return tourneeRepository.save(tournee);
    }

    private Recolte creerRecolte(StatutRecolte statut, String tourneeId) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(verger.getId());
        recolte.setAgriculteurId(agriculteur.getId());
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(statut);
        recolte.setTourneeId(tourneeId);
        recolte.setDateSouhaitee(Instant.now().plus(2, ChronoUnit.DAYS));
        recolte.setQuantiteEstimee(120);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("solution-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(role);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }

    private Verger creerVerger() {
        Verger v = new Verger();
        v.setNom("Verger alerte " + UUID.randomUUID().toString().substring(0, 4));
        v.setAgriculteurId(agriculteur.getId());
        v.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        v.setSuperficie(2.0);
        v.setStatut(StatutVerger.EN_ATTENTE);
        v.setDateCreation(Instant.now());
        return vergerRepository.save(v);
    }
}
