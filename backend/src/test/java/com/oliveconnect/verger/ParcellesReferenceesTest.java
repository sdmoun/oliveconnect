package com.oliveconnect.verger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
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
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.repository.ParcelleRepository;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcelles en collection séparée, référencées par vergerId (relation
 * un-à-plusieurs) : stockage, lecture et résumé groupé. La migration des
 * anciennes parcelles embarquées est testée dans config.MigrationParcellesTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ParcellesReferenceesTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VarieteOliveRepository varieteOliveRepository;
    @Autowired
    private ParcelleRepository parcelleRepository;
    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private String token;
    private String chemlaliId;
    private String chetouiId;

    @BeforeEach
    void setUp() {
        token = jwtService.generateToken(new CustomUserDetails(creerAgriculteur()));
        chemlaliId = creerVariete("Chemlali").getId();
        chetouiId = creerVariete("Chetoui").getId();
    }

    @Test
    void creation_parcellesDansLeurCollection_vergerSansTableau() throws Exception {
        String vergerId = creerVergerViaApi();

        List<Parcelle> parcelles = parcelleRepository.findByVergerIdOrderByNomAsc(vergerId);
        assertEquals(3, parcelles.size());
        assertTrue(parcelles.stream().allMatch(p -> vergerId.equals(p.getVergerId())));

        Document vergerBrut = mongoTemplate.getCollection("vergers")
                .find(new Document("_id", new ObjectId(vergerId))).first();
        assertFalse(vergerBrut.containsKey("parcelles"), "le verger ne doit plus embarquer ses parcelles");
    }

    @Test
    void lecture_nombreParcellesEtListeDesParcelles() throws Exception {
        String vergerId = creerVergerViaApi();

        mockMvc.perform(get("/api/vergers/{id}", vergerId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreParcelles").value(3))
                .andExpect(jsonPath("$.parcelles").doesNotExist());

        mockMvc.perform(get("/api/vergers/{id}/parcelles", vergerId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].nom").value("P1"))
                .andExpect(jsonPath("$[0].varieteNom").value("Chemlali"));
    }

    @Test
    void cartePublique_varietesDistinctesIssuesDeLaCollectionParcelles() throws Exception {
        String vergerId = creerVergerViaApi();

        mockMvc.perform(get("/api/vergers/public/carte"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + vergerId + "')].varietes[0]").value("Chemlali"))
                .andExpect(jsonPath("$[?(@.id=='" + vergerId + "')].varietes[1]").value("Chetoui"))
                .andExpect(jsonPath("$[?(@.id=='" + vergerId + "')].varietes.length()").value(2));
    }

    private String creerVergerViaApi() throws Exception {
        CreateVergerRequest request = new CreateVergerRequest(
                "Verger référencé", null, new GeoPointDto(10.5, 34.7), 6.0, List.of(
                new ParcelleDto("P2", 1.0, 10, 0, chetouiId),
                new ParcelleDto("P1", 2.0, 10, 0, chemlaliId),
                new ParcelleDto("P3", 1.0, 10, 0, chemlaliId)));

        String corps = mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombreParcelles").value(3))
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(corps);
        return json.get("id").asText();
    }

    private VarieteOlive creerVariete(String nom) {
        VarieteOlive variete = new VarieteOlive();
        variete.setNom(nom);
        variete.setTypeHuile("Extra vierge");
        variete.setPeriodeMaturiteTypique("Octobre-Décembre");
        return varieteOliveRepository.save(variete);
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
}
