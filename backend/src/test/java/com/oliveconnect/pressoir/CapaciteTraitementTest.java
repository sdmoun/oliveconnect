package com.oliveconnect.pressoir;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.pressoir.service.PressoirService;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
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
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Responsable du pressoir : il communique sa capacité de traitement jour par jour ; la
 * réception des bennes la respecte ; les responsables de collecte sont prévenus de
 * l'annonce et quand le pressoir approche de la saturation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CapaciteTraitementTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PressoirRepository pressoirRepository;
    @Autowired
    private PressoirService pressoirService;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private final LocalDate aujourdhui = FuseauMetier.jour(Instant.now());

    @Test
    void annonce_appliqueeAuPlanning_etCommuniqueeAuxResponsablesDeCollecte() throws Exception {
        Pressoir pressoir = creerPressoir(5000);
        Utilisateur responsablePressoir = creerUtilisateur(RoleUtilisateur.RESPONSABLE_PRESSOIR, pressoir.getId());
        Utilisateur collecte = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, null);
        LocalDate demain = aujourdhui.plusDays(1);

        mockMvc.perform(put("/api/pressoirs/{id}/capacites/{jour}", pressoir.getId(), demain)
                        .header("Authorization", "Bearer " + token(responsablePressoir)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capacite\":2000,\"motif\":\"Maintenance d'une presse\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacite").value(2000.0))
                .andExpect(jsonPath("$.annoncee").value(true));

        mockMvc.perform(get("/api/pressoirs/{id}/capacites", pressoir.getId())
                        .header("Authorization", "Bearer " + token(collecte)))
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[0].capacite").value(5000.0))
                .andExpect(jsonPath("$[1].capacite").value(2000.0))
                .andExpect(jsonPath("$[1].motif").value("Maintenance d'une presse"));
        assertTrue(recues(collecte, "CAPACITE_PRESSOIR").stream()
                .anyMatch(n -> n.getMessage().contains("2000 kg") && n.getMessage().contains("Maintenance")));

        // Retour à la capacité habituelle.
        mockMvc.perform(delete("/api/pressoirs/{id}/capacites/{jour}", pressoir.getId(), demain)
                        .header("Authorization", "Bearer " + token(responsablePressoir)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacite").value(5000.0))
                .andExpect(jsonPath("$.annoncee").value(false));
    }

    @Test
    void reception_respecteLaCapaciteAnnoncee_etFermeture() {
        Pressoir pressoir = creerPressoir(1000);
        pressoirService.annoncerCapacite(pressoir.getId(), aujourdhui, 100.0, "Panne");

        pressoirService.reserverCapacite(pressoir.getId(), aujourdhui, 60);
        assertThrows(BusinessRuleException.class, () -> pressoirService.reserverCapacite(pressoir.getId(), aujourdhui, 50),
                "100 kg annoncés aujourd'hui, pas les 1000 habituels");
        assertEquals(40.0, pressoirService.vueDuJour(pressoir.getId(), aujourdhui).capaciteRestanteDuJour());

        LocalDate ferme = aujourdhui.plusDays(2);
        pressoirService.annoncerCapacite(pressoir.getId(), ferme, 0.0, "Jour férié");
        assertThrows(BusinessRuleException.class, () -> pressoirService.reserverCapacite(pressoir.getId(), ferme, 1));
    }

    @Test
    void saturation_alerteUneSeuleFois_auFranchissementDuSeuil() {
        Pressoir pressoir = creerPressoir(100);
        Utilisateur collecte = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, null);
        LocalDate jour = aujourdhui.plusDays(3);

        pressoirService.reserverCapacite(pressoir.getId(), jour, 80);
        assertEquals(0, alertesPour(collecte, pressoir), "80 % : pas encore d'alerte");
        pressoirService.reserverCapacite(pressoir.getId(), jour, 10);
        assertEquals(1, alertesPour(collecte, pressoir), "90 % : seuil de 85 % franchi");
        pressoirService.reserverCapacite(pressoir.getId(), jour, 5);
        assertEquals(1, alertesPour(collecte, pressoir), "déjà prévenu : pas de deuxième alerte");
    }

    @Test
    void responsablePressoir_nAnnonceQuePourSonPressoir_etPasDansLePasse() throws Exception {
        Pressoir sien = creerPressoir(1000);
        Pressoir autre = creerPressoir(3000);
        Utilisateur responsablePressoir = creerUtilisateur(RoleUtilisateur.RESPONSABLE_PRESSOIR, sien.getId());

        // L'id demandé est ignoré : c'est son propre pressoir qui est modifié.
        mockMvc.perform(put("/api/pressoirs/{id}/capacites/{jour}", autre.getId(), aujourdhui)
                        .header("Authorization", "Bearer " + token(responsablePressoir)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capacite\":10}"))
                .andExpect(status().isOk());
        assertEquals(3000.0, pressoirService.vueDuJour(autre.getId(), aujourdhui).capaciteDuJour());
        assertEquals(10.0, pressoirService.vueDuJour(sien.getId(), aujourdhui).capaciteDuJour());

        mockMvc.perform(put("/api/pressoirs/{id}/capacites/{jour}", sien.getId(), aujourdhui.minusDays(1))
                        .header("Authorization", "Bearer " + token(responsablePressoir)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capacite\":10}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/pressoirs/{id}/capacites/{jour}", sien.getId(), aujourdhui)
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, null)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacite\":10}"))
                .andExpect(status().isForbidden());
    }

    private long alertesPour(Utilisateur destinataire, Pressoir pressoir) {
        return recues(destinataire, "PRESSOIR_PRESQUE_PLEIN").stream()
                .filter(n -> n.getMessage().contains(pressoir.getNom())).count();
    }

    private java.util.List<Notification> recues(Utilisateur destinataire, String type) {
        return notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(destinataire.getId()).stream()
                .filter(n -> n.getTypeEvenement().equals(type)).toList();
    }

    private Pressoir creerPressoir(double capacite) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom("Pressoir " + UUID.randomUUID().toString().substring(0, 8));
        pressoir.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        pressoir.setCapaciteJournaliere(capacite);
        return pressoirRepository.save(pressoir);
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role, String pressoirId) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom-" + UUID.randomUUID());
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("util-" + UUID.randomUUID() + "@oliveconnect.tn");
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
}
