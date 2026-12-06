package com.oliveconnect.verger;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Un verger doit avoir au moins une parcelle (diagramme de classes :
 * `Verger "1" *-- "1..*" Parcelle`). Vérifie le filet applicatif
 * (@NotEmpty sur CreateVergerRequest.parcelles) avant même d'atteindre
 * la base — les parcelles étant désormais dans leur propre collection, un
 * validateur $jsonSchema sur vergers ne peut plus vérifier cette cardinalité.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CreateVergerValidationTest {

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

    private String token;
    private String varieteId;

    @BeforeEach
    void setUp() {
        Utilisateur agriculteur = creerAgriculteur();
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
    void creationVergerSansParcelleEstRefusee() throws Exception {
        CreateVergerRequest request = new CreateVergerRequest(
                "Verger sans parcelle", null, new GeoPointDto(10.5, 34.7), 3.0, List.of());

        mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    /**
     * Une parcelle est un sous-ensemble physique du verger : la somme de leurs
     * superficies ne peut pas dépasser celle du verger (ParcelleService.verifierSuperficie).
     */
    @Test
    void sommeParcelles_egaleSuperficieVerger_201() throws Exception {
        CreateVergerRequest request = creerRequete(3.0, List.of(
                new ParcelleDto("Parcelle A", 1.5, 10, 0, varieteId),
                new ParcelleDto("Parcelle B", 1.5, 10, 0, varieteId)));

        mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    @Test
    void sommeParcelles_inferieureSuperficieVerger_201() throws Exception {
        CreateVergerRequest request = creerRequete(3.0, List.of(
                new ParcelleDto("Parcelle A", 1.0, 10, 0, varieteId)));

        mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    @Test
    void sommeParcelles_superieureSuperficieVerger_400() throws Exception {
        CreateVergerRequest request = creerRequete(3.0, List.of(
                new ParcelleDto("Parcelle A", 2.0, 10, 0, varieteId),
                new ParcelleDto("Parcelle B", 1.5, 10, 0, varieteId)));

        mockMvc.perform(post("/api/vergers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    private CreateVergerRequest creerRequete(double superficie, List<ParcelleDto> parcelles) {
        return new CreateVergerRequest(
                "Verger test", null, new GeoPointDto(10.5, 34.7), superficie, parcelles);
    }
}
