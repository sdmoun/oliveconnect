package com.oliveconnect.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.alerte.repository.AlerteVergerRepository;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.variete.entity.VarieteOlive;
import com.oliveconnect.variete.repository.VarieteOliveRepository;
import com.oliveconnect.verger.dto.ParcelleDto;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Deux agriculteurs A et B : pour chaque endpoint corrigé contre l'IDOR,
 * A accède à sa propre donnée (200) et B tente d'accéder à celle de A (403).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IdorAccessControlTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private VarieteOliveRepository varieteOliveRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private AlerteVergerRepository alerteVergerRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private Utilisateur agriculteurA;
    private Utilisateur agriculteurB;
    private Utilisateur responsableCollecte;
    private String tokenA;
    private String tokenB;
    private String tokenResponsable;
    private String varieteId;

    @BeforeEach
    void setUp() {
        agriculteurA = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        agriculteurB = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        responsableCollecte = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        tokenA = token(agriculteurA);
        tokenB = token(agriculteurB);
        tokenResponsable = token(responsableCollecte);
        varieteId = creerVariete().getId();
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("test-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(role);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }

    private VarieteOlive creerVariete() {
        VarieteOlive variete = new VarieteOlive();
        variete.setNom("Chemlali");
        variete.setTypeHuile("Extra vierge");
        variete.setPeriodeMaturiteTypique("Octobre-Décembre");
        return varieteOliveRepository.save(variete);
    }

    private Verger creerVerger(String agriculteurId) {
        Verger verger = new Verger();
        verger.setNom("Verger de test");
        verger.setAgriculteurId(agriculteurId);
        verger.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        verger.setSuperficie(3.2);
        verger.setStatut(StatutVerger.EN_ATTENTE);
        verger.setNiveauMaturite(0.2);
        verger.setDateCreation(Instant.now());
        return vergerRepository.save(verger);
    }


    private Recolte creerRecolte(String agriculteurId, String vergerId) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(vergerId);
        recolte.setAgriculteurId(agriculteurId);
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(StatutRecolte.DEMANDEE);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(100.0);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private AlerteVerger creerAlerte(String agriculteurId, String vergerId) {
        AlerteVerger alerte = new AlerteVerger();
        alerte.setVergerId(vergerId);
        alerte.setAgriculteurId(agriculteurId);
        alerte.setType(TypeAlerte.RAVAGEUR);
        alerte.setDescription("Alerte de test");
        alerte.setGeolocalisation(new GeoJsonPoint(10.5, 34.7));
        alerte.setStatut(StatutAlerte.NOUVELLE);
        alerte.setDateSignalement(Instant.now());
        return alerteVergerRepository.save(alerte);
    }

    private Notification creerNotification(String destinataireId) {
        Notification notification = new Notification();
        notification.setDestinataireId(destinataireId);
        notification.setTypeEvenement("TEST");
        notification.setMessage("Notification de test");
        notification.setDateEnvoi(Instant.now());
        return notificationRepository.save(notification);
    }

    // --- PATCH /api/vergers/{id}/maturite ---

    @Test
    void maturite_proprietaire_200() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        mockMvc.perform(patch("/api/vergers/{id}/maturite", verger.getId())
                        .param("niveauMaturite", "0.9")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void maturite_autre_agriculteur_403() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        mockMvc.perform(patch("/api/vergers/{id}/maturite", verger.getId())
                        .param("niveauMaturite", "0.9")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    // --- GET /api/vergers/{id} ---

    @Test
    void vergerFindById_proprietaire_200() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        mockMvc.perform(get("/api/vergers/{id}", verger.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void vergerFindById_autreAgriculteur_403() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        mockMvc.perform(get("/api/vergers/{id}", verger.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    @Test
    void vergerFindById_responsableCollecte_200() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        mockMvc.perform(get("/api/vergers/{id}", verger.getId())
                        .header("Authorization", "Bearer " + tokenResponsable))
                .andExpect(status().isOk());
    }

    // --- GET /api/vergers/{id}/parcelles : même contrôle de propriété que le verger ---

    @Test
    void parcellesVerger_proprietaire_200() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        mockMvc.perform(get("/api/vergers/{id}/parcelles", verger.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void parcellesVerger_autreAgriculteur_403() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        mockMvc.perform(get("/api/vergers/{id}/parcelles", verger.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    // --- GET /api/vergers?agriculteurId=... : paramètre ignoré pour un AGRICULTEUR ---

    @Test
    void vergerFindAll_agriculteurIgnoreParametreAutrui() throws Exception {
        Verger vergerDeA = creerVerger(agriculteurA.getId());
        Verger vergerDeB = creerVerger(agriculteurB.getId());

        mockMvc.perform(get("/api/vergers")
                        .param("agriculteurId", agriculteurB.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + vergerDeA.getId() + "')]").exists())
                .andExpect(jsonPath("$[?(@.id=='" + vergerDeB.getId() + "')]").doesNotExist());
    }

    @Test
    void vergerFindAll_responsableCollecte_filtreRespecte_200() throws Exception {
        Verger vergerDeB = creerVerger(agriculteurB.getId());

        mockMvc.perform(get("/api/vergers")
                        .param("agriculteurId", agriculteurB.getId())
                        .header("Authorization", "Bearer " + tokenResponsable))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + vergerDeB.getId() + "')]").exists());
    }

    // --- GET /api/recoltes/{id} ---

    @Test
    void recolteFindById_proprietaire_200() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        Recolte recolte = creerRecolte(agriculteurA.getId(), verger.getId());
        mockMvc.perform(get("/api/recoltes/{id}", recolte.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void recolteFindById_autreAgriculteur_403() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        Recolte recolte = creerRecolte(agriculteurA.getId(), verger.getId());
        mockMvc.perform(get("/api/recoltes/{id}", recolte.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    // --- GET /api/alertes/{id} ---

    @Test
    void alerteFindById_proprietaire_200() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        AlerteVerger alerte = creerAlerte(agriculteurA.getId(), verger.getId());
        mockMvc.perform(get("/api/alertes/{id}", alerte.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void alerteFindById_autreAgriculteur_403() throws Exception {
        Verger verger = creerVerger(agriculteurA.getId());
        AlerteVerger alerte = creerAlerte(agriculteurA.getId(), verger.getId());
        mockMvc.perform(get("/api/alertes/{id}", alerte.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    // --- PATCH /api/notifications/lues : seulement les notifications de l'appelant ---

    @Test
    void notificationsMarquerToutesLues_seulementCellesDeLAppelant() throws Exception {
        creerNotification(agriculteurA.getId());
        creerNotification(agriculteurA.getId());
        creerNotification(agriculteurB.getId());

        mockMvc.perform(patch("/api/notifications/lues")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modifiees").value(2));

        mockMvc.perform(get("/api/notifications/non-lues/count")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(jsonPath("$.nonLues").value(0));
        mockMvc.perform(get("/api/notifications/non-lues/count")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(jsonPath("$.nonLues").value(1));
    }

    // --- PATCH /api/notifications/{id}/lue : vérifié pour tous les rôles ---

    @Test
    void notificationMarquerLue_destinataire_200() throws Exception {
        Notification notification = creerNotification(agriculteurA.getId());
        mockMvc.perform(patch("/api/notifications/{id}/lue", notification.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void notificationMarquerLue_autreUtilisateur_403() throws Exception {
        Notification notification = creerNotification(agriculteurA.getId());
        mockMvc.perform(patch("/api/notifications/{id}/lue", notification.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    // --- POST /api/vergers : agriculteurId source de vérité selon le rôle ---

    @Test
    void creerVerger_agriculteur_idForgeIgnore() throws Exception {
        String corpsAvecIdForge = objectMapper.writeValueAsString(new CreateVergerRequestTest(
                "Verger forgé", agriculteurB.getId(), new GeoPointTest(10.0, 34.0), 1.5, uneParcelleTest()
        ));

        mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpsAvecIdForge))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agriculteurId").value(agriculteurA.getId()));
    }

    @Test
    void creerVerger_responsableSansAgriculteurId_400() throws Exception {
        String corpsSansAgriculteurId = objectMapper.writeValueAsString(new CreateVergerRequestTest(
                "Verger sans proprietaire", null, new GeoPointTest(10.0, 34.0), 1.5, uneParcelleTest()
        ));

        mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + tokenResponsable)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpsSansAgriculteurId))
                .andExpect(status().isBadRequest());
    }

    // --- GET /api/vergers/public/carte : aucune donnée personnelle, sans authentification ---

    @Test
    void cartePublique_sansAuthentification_sansDonneePersonnelle() throws Exception {
        creerVerger(agriculteurA.getId());

        mockMvc.perform(get("/api/vergers/public/carte"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("agriculteurId"))));
    }

    private List<ParcelleDto> uneParcelleTest() {
        return List.of(new ParcelleDto("Parcelle 1", 1.0, 50, 0.0, varieteId));
    }

    private record GeoPointTest(double longitude, double latitude) {
    }

    private record CreateVergerRequestTest(
            String nom, String agriculteurId, GeoPointTest localisation, double superficie,
            List<ParcelleDto> parcelles
    ) {
    }
}
