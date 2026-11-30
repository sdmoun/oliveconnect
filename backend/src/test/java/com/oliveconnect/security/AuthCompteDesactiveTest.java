package com.oliveconnect.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Le statut "compte désactivé" ne doit être révélé qu'après un mot de passe
 * correct (voir SecurityConfig.authenticationProvider) : un mot de passe
 * erroné renvoie toujours le même message, que le compte soit actif ou non —
 * sinon on révèle l'existence/statut d'un compte sans avoir prouvé qu'on
 * connaît son mot de passe (anti-énumération).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthCompteDesactiveTest {

    private static final String MOT_DE_PASSE = "Passw0rd!2026";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void motDePasseErrone_compteActifOuDesactive_memeMessage() throws Exception {
        Utilisateur compteActif = creerUtilisateur(true);
        Utilisateur compteDesactive = creerUtilisateur(false);

        String messageCompteActif = tenterConnexion(compteActif.getEmail(), "MauvaisMotDePasse!2026");
        String messageCompteDesactive = tenterConnexion(compteDesactive.getEmail(), "MauvaisMotDePasse!2026");

        assertEquals(messageCompteActif, messageCompteDesactive,
                "un mot de passe faux doit renvoyer le même message, compte actif ou non");
    }

    @Test
    void motDePasseCorrect_compteDesactive_messageDistinctDuMotDePasseErrone() throws Exception {
        Utilisateur compteDesactive = creerUtilisateur(false);

        String messageMotDePasseErrone = tenterConnexion(compteDesactive.getEmail(), "MauvaisMotDePasse!2026");
        String messageMotDePasseCorrect = tenterConnexion(compteDesactive.getEmail(), MOT_DE_PASSE);

        assertNotEquals(messageMotDePasseErrone, messageMotDePasseCorrect,
                "le message 'compte désactivé' ne doit apparaître qu'avec le bon mot de passe");
    }

    private String tenterConnexion(String email, String motDePasse) throws Exception {
        String corps = objectMapper.writeValueAsString(new LoginRequest(email, motDePasse));
        String reponse = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(reponse).get("message").asText();
    }

    private Utilisateur creerUtilisateur(boolean actif) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("util-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode(MOT_DE_PASSE));
        utilisateur.setRole(RoleUtilisateur.AGRICULTEUR);
        utilisateur.setActif(actif);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }
}
