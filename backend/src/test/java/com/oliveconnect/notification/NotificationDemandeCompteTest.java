package com.oliveconnect.notification;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Une inscription agriculteur (POST /api/auth/inscription) notifie les administrateurs actifs. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationDemandeCompteTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void inscription_notifieLesAdministrateursActifsSeulement() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR, true);
        Utilisateur adminInactif = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR, false);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE, true);
        String email = "demande-" + UUID.randomUUID() + "@oliveconnect.tn";

        mockMvc.perform(post("/api/auth/inscription")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nom":"Trabelsi","prenom":"Salma","email":"%s","motDePasse":"Passw0rd!2026"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        List<Notification> recues = notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(admin.getId());
        assertEquals(1, recues.size());
        assertEquals("DEMANDE_COMPTE", recues.get(0).getTypeEvenement());
        assertTrue(recues.get(0).getMessage().contains("Salma Trabelsi"), recues.get(0).getMessage());
        assertTrue(recues.get(0).getMessage().contains(email));

        assertTrue(notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(adminInactif.getId()).isEmpty(),
                "un administrateur désactivé n'est pas notifié");
        assertTrue(notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(responsable.getId()).isEmpty(),
                "les demandes de compte ne concernent que les administrateurs");
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role, boolean actif) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("compte-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(role);
        utilisateur.setActif(actif);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }
}
