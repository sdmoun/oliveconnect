package com.oliveconnect.donneeexterne;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Bouton admin « Lancer l'import maintenant » (POST /api/donnees-externes/importer). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DonneeExterneControllerTest {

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
    void declencherImportManuel_nonAdmin_403() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);

        mockMvc.perform(post("/api/donnees-externes/importer")
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isForbidden());
    }

    @Test
    void declencherImportManuel_admin_200AvecLeJournal() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);

        String reponse = mockMvc.perform(post("/api/donnees-externes/importer")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode journal = objectMapper.readTree(reponse);
        assertTrue(journal.isArray());
        assertTrue(journal.size() > 0, "le journal doit contenir une entrée par fichier importé");
        JsonNode premiere = journal.get(0);
        assertTrue(premiere.has("fichier"));
        assertTrue(premiere.has("date"));
        assertTrue(premiere.has("crees"));
        assertTrue(premiere.has("misAJour"));
        assertTrue(premiere.has("rejets"));
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom-" + UUID.randomUUID());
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
