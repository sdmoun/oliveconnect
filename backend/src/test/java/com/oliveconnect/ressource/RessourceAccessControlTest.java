package com.oliveconnect.ressource;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Moindre privilège : RESPONSABLE_PRESSOIR n'a PAS accès à GET /api/ressources (réservé à
 * RESPONSABLE_LOGISTIQUE/RESPONSABLE_COLLECTE/ADMINISTRATEUR) — il a son propre endpoint
 * minimal, GET /api/ressources/bennes-disponibles, pour la liste déroulante « Benne » de
 * l'écran « Réceptions au pressoir ».
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RessourceAccessControlTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void findAll_responsablePressoir_403() throws Exception {
        Utilisateur responsablePressoir = creerUtilisateur(RoleUtilisateur.RESPONSABLE_PRESSOIR);

        mockMvc.perform(get("/api/ressources").param("type", "BENNE")
                        .header("Authorization", "Bearer " + token(responsablePressoir)))
                .andExpect(status().isForbidden());
    }

    @Test
    void findAll_agriculteur_403() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);

        mockMvc.perform(get("/api/ressources")
                        .header("Authorization", "Bearer " + token(agriculteur)))
                .andExpect(status().isForbidden());
    }

    @Test
    void bennesDisponibles_responsablePressoir_200() throws Exception {
        Utilisateur responsablePressoir = creerUtilisateur(RoleUtilisateur.RESPONSABLE_PRESSOIR);

        mockMvc.perform(get("/api/ressources/bennes-disponibles")
                        .header("Authorization", "Bearer " + token(responsablePressoir)))
                .andExpect(status().isOk());
    }

    @Test
    void bennesDisponibles_agriculteur_403() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);

        mockMvc.perform(get("/api/ressources/bennes-disponibles")
                        .header("Authorization", "Bearer " + token(agriculteur)))
                .andExpect(status().isForbidden());
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("util-" + UUID.randomUUID() + "@oliveconnect.tn");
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
}
