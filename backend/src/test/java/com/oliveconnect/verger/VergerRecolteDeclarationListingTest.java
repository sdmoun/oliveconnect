package com.oliveconnect.verger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.variete.entity.VarieteOlive;
import com.oliveconnect.variete.repository.VarieteOliveRepository;
import com.oliveconnect.verger.dto.CreateVergerRequest;
import com.oliveconnect.verger.dto.GeoPointDto;
import com.oliveconnect.verger.dto.ParcelleDto;
import org.junit.jupiter.api.BeforeEach;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Non-régression : un AGRICULTEUR qui crée un verger (puis une récolte sur ce verger)
 * doit le retrouver dans les listes qui lui sont destinées. Couvre le bug observé en
 * production où un verger créé n'apparaissait dans aucune liste : le document en base
 * n'avait pas d'agriculteurId (donnée orpheline antérieure à l'affectation automatique
 * de l'agriculteurId dans VergerService.create/RecolteController.declarer) — ce test
 * vérifie que le flux complet POST puis GET fonctionne de bout en bout avec le code actuel.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VergerRecolteDeclarationListingTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VarieteOliveRepository varieteOliveRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private Utilisateur agriculteur;
    private String token;
    private String varieteId;

    @BeforeEach
    void setUp() {
        agriculteur = creerAgriculteur();
        token = jwtService.generateToken(new CustomUserDetails(agriculteur));
        varieteId = creerVariete().getId();
    }

    private VarieteOlive creerVariete() {
        VarieteOlive variete = new VarieteOlive();
        variete.setNom("Chemlali");
        variete.setTypeHuile("Extra vierge");
        variete.setPeriodeMaturiteTypique("Octobre-Décembre");
        return varieteOliveRepository.save(variete);
    }

    private List<ParcelleDto> uneParcelle() {
        return List.of(new ParcelleDto(null, "Parcelle 1", 1.0, 50, 0.0, varieteId));
    }

    private Utilisateur creerAgriculteur() {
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

    @Test
    void vergerCree_apparaitDansLaListe_avecEtSansParametreAgriculteurId() throws Exception {
        CreateVergerRequest request = new CreateVergerRequest(
                "Verger de ali", null, new GeoPointDto(10.5, 34.7), 3.0, uneParcelle());

        String reponseCreation = mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agriculteurId").value(agriculteur.getId()))
                .andReturn().getResponse().getContentAsString();

        String vergerId = objectMapper.readTree(reponseCreation).get("id").asText();

        mockMvc.perform(get("/api/vergers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + vergerId + "')]").exists());

        mockMvc.perform(get("/api/vergers")
                        .param("agriculteurId", agriculteur.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + vergerId + "')]").exists());
    }

    @Test
    void recolteDeclaree_apparaitDansMesRecoltes() throws Exception {
        CreateVergerRequest requeteVerger = new CreateVergerRequest(
                "Verger de ali", null, new GeoPointDto(10.5, 34.7), 3.0, uneParcelle());

        String reponseVerger = mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requeteVerger)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String vergerId = objectMapper.readTree(reponseVerger).get("id").asText();

        String requeteRecolte = """
                {
                    "vergerId": "%s",
                    "type": "%s",
                    "dateSouhaitee": "%s",
                    "quantiteEstimee": 120.0
                }
                """.formatted(vergerId, TypeRecolte.PLANIFIEE, Instant.now());

        String reponseRecolte = mockMvc.perform(post("/api/recoltes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requeteRecolte))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agriculteurId").value(agriculteur.getId()))
                .andReturn().getResponse().getContentAsString();
        String recolteId = objectMapper.readTree(reponseRecolte).get("id").asText();

        mockMvc.perform(get("/api/recoltes/mes-recoltes")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + recolteId + "')]").exists());
    }
}
