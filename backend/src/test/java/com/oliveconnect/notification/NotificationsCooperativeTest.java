package com.oliveconnect.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.alerte.dto.CreateAlerteRequest;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.recolte.dto.CreateRecolteRequest;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.dto.GeoPointDto;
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
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Qui est notifié de quoi :
 * - déclaration de récolte, signalement d'alerte, annulation par l'agriculteur
 *   → les responsables de collecte ACTIFS (pas l'agriculteur, qui a un message éphémère à l'écran) ;
 * - validation d'une récolte → l'agriculteur.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationsCooperativeTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private Utilisateur agriculteur;
    private Utilisateur responsableActif;
    private Utilisateur responsableInactif;
    private Verger verger;

    @BeforeEach
    void setUp() {
        agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR, true);
        responsableActif = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, true);
        responsableInactif = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, false);
        verger = creerVerger(agriculteur.getId());
    }

    @Test
    void declarationRecolte_notifieLesResponsablesActifs_pasLAgriculteur() throws Exception {
        declarerRecolte();

        List<Notification> recues = notificationsDe(responsableActif);
        assertEquals(1, recues.size());
        assertEquals("RECOLTE_DECLAREE", recues.get(0).getTypeEvenement());
        assertTrue(recues.get(0).getMessage().contains("« " + verger.getNom() + " »"),
                "le message cite le nom du verger : " + recues.get(0).getMessage());
        assertTrue(recues.get(0).getMessage().contains(agriculteur.getPrenom() + " " + agriculteur.getNom()));

        assertEquals(0, notificationsDe(responsableInactif).size(), "un compte désactivé n'est pas notifié");
        assertEquals(0, notificationsDe(agriculteur).size(), "l'agriculteur n'a qu'un message éphémère à l'écran");
    }

    @Test
    void validationRecolte_notifieLAgriculteur() throws Exception {
        String recolteId = declarerRecolte();

        mockMvc.perform(patch("/api/recoltes/{id}/valider", recolteId)
                        .header("Authorization", "Bearer " + token(responsableActif)))
                .andExpect(status().isOk());

        List<Notification> recues = notificationsDe(agriculteur);
        assertEquals(1, recues.size());
        assertEquals("RECOLTE_VALIDEE", recues.get(0).getTypeEvenement());
        assertTrue(recues.get(0).getMessage().contains("validée"));
    }

    @Test
    void annulationParLAgriculteur_notifieLesResponsables() throws Exception {
        String recolteId = declarerRecolte();

        mockMvc.perform(patch("/api/recoltes/{id}/annuler", recolteId)
                        .header("Authorization", "Bearer " + token(agriculteur)))
                .andExpect(status().isOk());

        List<Notification> recues = notificationsDe(responsableActif);
        assertEquals(2, recues.size(), "déclaration puis annulation");
        assertEquals("RECOLTE_ANNULEE", recues.get(0).getTypeEvenement(), "la plus récente en premier");
        assertEquals(0, notificationsDe(agriculteur).size());
    }

    @Test
    void signalementAlerte_notifieLesResponsablesActifs_pasLAgriculteur() throws Exception {
        CreateAlerteRequest request = new CreateAlerteRequest(
                verger.getId(), TypeAlerte.RAVAGEUR, "Mouche de l'olive sur la parcelle nord", new GeoPointDto(10.5, 34.7));

        mockMvc.perform(post("/api/alertes")
                        .header("Authorization", "Bearer " + token(agriculteur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        List<Notification> recues = notificationsDe(responsableActif);
        assertEquals(1, recues.size());
        assertEquals("ALERTE_SIGNALEE", recues.get(0).getTypeEvenement());
        assertTrue(recues.get(0).getMessage().contains("« Ravageur »"), recues.get(0).getMessage());
        assertEquals(0, notificationsDe(responsableInactif).size());
        assertEquals(0, notificationsDe(agriculteur).size());
    }

    private String declarerRecolte() throws Exception {
        CreateRecolteRequest request = new CreateRecolteRequest(
                verger.getId(), TypeRecolte.URGENTE, Instant.now().plus(3, ChronoUnit.DAYS), 250, null);
        String corps = mockMvc.perform(post("/api/recoltes")
                        .header("Authorization", "Bearer " + token(agriculteur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(corps).get("id").asText();
    }

    private List<Notification> notificationsDe(Utilisateur utilisateur) {
        return notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(utilisateur.getId());
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role, boolean actif) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom" + UUID.randomUUID().toString().substring(0, 4));
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("notif-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(role);
        utilisateur.setActif(actif);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }

    private Verger creerVerger(String agriculteurId) {
        Verger v = new Verger();
        v.setNom("Verger notif " + UUID.randomUUID().toString().substring(0, 4));
        v.setAgriculteurId(agriculteurId);
        v.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        v.setSuperficie(2.0);
        v.setStatut(StatutVerger.EN_ATTENTE);
        v.setDateCreation(Instant.now());
        return vergerRepository.save(v);
    }
}
