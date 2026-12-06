package com.oliveconnect.pressoir;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Diagramme de classes : ResponsablePressoir "1" -- "1" Pressoir — chaque pressoir a son compte, un seul. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UnCompteParPressoirTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PressoirRepository pressoirRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void secondCompteSurLeMemePressoir_refuse_etReferenceTenueDesDeuxCotes() throws Exception {
        String admin = tokenAdmin();
        Pressoir pressoir = creerPressoir();

        String id = creerCompte(admin, pressoir.getId()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        assertEquals(id, pressoirRepository.findById(pressoir.getId()).orElseThrow().getResponsablePressoirId());

        creerCompte(admin, pressoir.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("un pressoir = un compte")));
    }

    @Test
    void compteDeplaceVersUnAutrePressoir_liberelAncien() throws Exception {
        String admin = tokenAdmin();
        Pressoir ancien = creerPressoir();
        Pressoir nouveau = creerPressoir();
        String id = creerCompte(admin, ancien.getId()).andReturn().getResponse().getContentAsString()
                .replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(put("/api/utilisateurs/{id}", id).header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"N\",\"prenom\":\"P\",\"email\":\"pr-" + UUID.randomUUID()
                                + "@oliveconnect.tn\",\"role\":\"RESPONSABLE_PRESSOIR\",\"pressoirId\":\"" + nouveau.getId() + "\"}"))
                .andExpect(status().isOk());

        assertNull(pressoirRepository.findById(ancien.getId()).orElseThrow().getResponsablePressoirId());
        assertEquals(id, pressoirRepository.findById(nouveau.getId()).orElseThrow().getResponsablePressoirId());
        // L'ancien pressoir, libéré, peut recevoir un nouveau compte.
        creerCompte(admin, ancien.getId()).andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions creerCompte(String admin, String pressoirId) throws Exception {
        return mockMvc.perform(post("/api/utilisateurs").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\":\"N\",\"prenom\":\"P\",\"email\":\"pr-" + UUID.randomUUID()
                        + "@oliveconnect.tn\",\"motDePasse\":\"Passw0rd!2026\",\"role\":\"RESPONSABLE_PRESSOIR\",\"pressoirId\":\""
                        + pressoirId + "\"}"));
    }

    private Pressoir creerPressoir() {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom("Pressoir " + UUID.randomUUID().toString().substring(0, 8));
        pressoir.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        pressoir.setCapaciteJournaliere(1000);
        return pressoirRepository.save(pressoir);
    }

    private String tokenAdmin() {
        Utilisateur admin = new Utilisateur();
        admin.setNom("Admin");
        admin.setPrenom("Test");
        admin.setEmail("admin-" + UUID.randomUUID() + "@oliveconnect.tn");
        admin.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        admin.setRole(RoleUtilisateur.ADMINISTRATEUR);
        admin.setActif(true);
        admin.setDateCreation(Instant.now());
        return jwtService.generateToken(new CustomUserDetails(utilisateurRepository.save(admin)));
    }
}
