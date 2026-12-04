package com.oliveconnect.donneeexterne;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
    @Autowired
    private VergerRepository vergerRepository;

    @Test
    void meteoParVerger_agriculteurNonProprietaire_403() throws Exception {
        Utilisateur proprietaire = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur autreAgriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Verger verger = creerVerger(proprietaire.getId());

        mockMvc.perform(get("/api/donnees-externes/meteo/" + verger.getId())
                        .header("Authorization", "Bearer " + token(autreAgriculteur)))
                .andExpect(status().isForbidden());
    }

    @Test
    void meteoParVerger_proprietaire_200() throws Exception {
        Utilisateur proprietaire = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Verger verger = creerVerger(proprietaire.getId());

        mockMvc.perform(get("/api/donnees-externes/meteo/" + verger.getId())
                        .header("Authorization", "Bearer " + token(proprietaire)))
                .andExpect(status().isOk());
    }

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

    private Verger creerVerger(String agriculteurId) {
        Verger verger = new Verger();
        verger.setNom("verger-test-" + UUID.randomUUID());
        verger.setAgriculteurId(agriculteurId);
        verger.setLocalisation(new GeoJsonPoint(10.76, 34.74));
        verger.setSuperficie(5.0);
        verger.setStatut(StatutVerger.EN_ATTENTE);
        verger.setDateCreation(Instant.now());
        Parcelle parcelle = new Parcelle();
        parcelle.setId(UUID.randomUUID().toString());
        parcelle.setNom("Parcelle test");
        parcelle.setSuperficie(5.0);
        parcelle.setNombreArbres(50);
        verger.setParcelles(List.of(parcelle));
        return vergerRepository.save(verger);
    }
}
