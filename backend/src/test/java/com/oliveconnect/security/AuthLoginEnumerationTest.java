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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Un échec de connexion ne doit pas permettre de distinguer « email inconnu »
 * de « mot de passe erroné » (anti-énumération de comptes) : les deux cas
 * doivent renvoyer le même statut et le même message. Repose sur
 * DaoAuthenticationProvider.hideUserNotFoundExceptions (true par défaut, non
 * désactivé dans SecurityConfig) qui transforme UsernameNotFoundException en
 * BadCredentialsException — ce test verrouille ce comportement.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthLoginEnumerationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void emailInconnu_etMotDePasseErrone_renvoientLeMemeStatutEtLeMemeMessage() throws Exception {
        Utilisateur utilisateur = creerUtilisateur();

        String corpsEmailInconnu = objectMapper.writeValueAsString(
                new LoginRequest("inconnu-" + UUID.randomUUID() + "@oliveconnect.tn", "Passw0rd!2026"));
        String corpsMotDePasseErrone = objectMapper.writeValueAsString(
                new LoginRequest(utilisateur.getEmail(), "MauvaisMotDePasse!2026"));

        String messageEmailInconnu = tenterConnexionEtRecupererMessage(corpsEmailInconnu);
        String messageMotDePasseErrone = tenterConnexionEtRecupererMessage(corpsMotDePasseErrone);

        assertEquals(messageEmailInconnu, messageMotDePasseErrone,
                "les deux échecs doivent renvoyer le même message, sans révéler lequel des deux champs est en cause");
    }

    private String tenterConnexionEtRecupererMessage(String corps) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(reponse).get("message").asText();
    }

    private Utilisateur creerUtilisateur() {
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
}
