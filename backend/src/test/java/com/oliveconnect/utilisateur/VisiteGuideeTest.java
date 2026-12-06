package com.oliveconnect.utilisateur;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.security.dto.LoginRequest;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Aide en ligne (sujet §III.1) : la visite guidée est proposée à un nouvel
 * utilisateur (visiteGuideeVue = false à la connexion), puis plus jamais une
 * fois suivie ou refusée, quel que soit l'appareil (état stocké sur le compte).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VisiteGuideeTest {

    private static final String MOT_DE_PASSE = "Passw0rd!2026";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void nouvelUtilisateur_seVoitProposerLaVisite_puisPlusApresLAvoirVue() throws Exception {
        Utilisateur agriculteur = creerAgriculteur();

        connexion(agriculteur).andExpect(jsonPath("$.visiteGuideeVue").value(false));

        mockMvc.perform(patch("/api/utilisateurs/moi/visite-guidee")
                        .header("Authorization", "Bearer " + jwtService.generateToken(new CustomUserDetails(agriculteur))))
                .andExpect(status().isNoContent());

        assertTrue(utilisateurRepository.findById(agriculteur.getId()).orElseThrow().isVisiteGuideeVue());
        connexion(agriculteur).andExpect(jsonPath("$.visiteGuideeVue").value(true));
    }

    @Test
    void marquerLaVisite_exigeUneConnexion() throws Exception {
        mockMvc.perform(patch("/api/utilisateurs/moi/visite-guidee"))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions connexion(Utilisateur utilisateur) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(utilisateur.getEmail(), MOT_DE_PASSE))))
                .andExpect(status().isOk());
    }

    private Utilisateur creerAgriculteur() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom-" + UUID.randomUUID());
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("visite-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode(MOT_DE_PASSE));
        utilisateur.setRole(RoleUtilisateur.AGRICULTEUR);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }
}
