package com.oliveconnect.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.StatutCompte;
import com.oliveconnect.security.dto.LoginRequest;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Un document utilisateur créé avant l'introduction de statutCompte n'a pas
 * cette clé en base : la migration doit la renseigner à VALIDE pour que les
 * requêtes qui filtrent dessus (findByRoleAndStatutCompte) le voient, et pour
 * que la connexion reste possible (StatutCompteUserDetailsChecker ne doit pas
 * le traiter comme EN_ATTENTE).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MigrationStatutCompteTest {

    @Autowired
    private DatabaseBootstrap databaseBootstrap;
    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void utilisateurSansStatutCompte_apresMigration_valideEtConnexionPossible() throws Exception {
        String email = "migre-" + UUID.randomUUID() + "@oliveconnect.tn";
        String motDePasse = "Passw0rd!2026";
        mongoTemplate.getCollection("utilisateurs").insertOne(
                new Document("nom", "Nom")
                        .append("prenom", "Prenom")
                        .append("email", email)
                        .append("motDePasseHash", passwordEncoder.encode(motDePasse))
                        .append("role", "AGRICULTEUR")
                        .append("actif", true)
                        .append("dateCreation", new Date()));
        // Volontairement : pas de clé "statutCompte" dans ce document.

        databaseBootstrap.migrerStatutCompteManquant();
        databaseBootstrap.migrerStatutCompteManquant();

        Utilisateur apres = utilisateurRepository.findByEmail(email).orElseThrow();
        assertEquals(StatutCompte.VALIDE, apres.getStatutCompte());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, motDePasse))))
                .andExpect(status().isOk());
    }
}
