package com.oliveconnect.pressoir;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.QualiteOlive;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Diagramme de classes : ResponsablePressoir "1" --> "1" Pressoir. Un
 * RESPONSABLE_PRESSOIR ne doit pouvoir enregistrer une réception que sur son
 * propre pressoir, même s'il force un autre id de pressoir dans l'URL (IDOR).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReceptionPressoirOwnershipTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PressoirRepository pressoirRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void responsablePressoir_forceUnAutrePressoirDansLUrl_receptionEnregistreeSurSonProprePressoir() throws Exception {
        Pressoir pressoirAssigne = creerPressoir("Pressoir assigné");
        Pressoir autrePressoir = creerPressoir("Autre pressoir");
        Utilisateur responsable = creerResponsablePressoir(pressoirAssigne.getId());

        String benneId = "benne-" + UUID.randomUUID();
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setStatut(StatutTournee.EN_COURS);
        tournee.setRessourcesAffectees(
                List.of(new AffectationRessource(benneId, TypeRessource.BENNE, Instant.now(), Instant.now())));
        tournee = tourneeRepository.save(tournee);

        CreateReceptionRequest request = new CreateReceptionRequest(
                tournee.getId(), benneId, 100.0, QualiteOlive.EXTRA);

        String reponse = mockMvc.perform(post("/api/pressoirs/{id}/receptions", autrePressoir.getId())
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String pressoirIdEnregistre = objectMapper.readTree(reponse).get("pressoirId").asText();
        assertEquals(pressoirAssigne.getId(), pressoirIdEnregistre,
                "la réception doit être enregistrée sur le pressoir du responsable, pas celui demandé dans l'URL");
    }

    private Pressoir creerPressoir(String nom) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom(nom);
        pressoir.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        pressoir.setCapaciteTotale(1000.0);
        pressoir.setCapaciteDisponible(1000.0);
        return pressoirRepository.save(pressoir);
    }

    private Utilisateur creerResponsablePressoir(String pressoirId) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("responsable-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(RoleUtilisateur.RESPONSABLE_PRESSOIR);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        ProfilUtilisateur profil = new ProfilUtilisateur();
        profil.setPressoirId(pressoirId);
        utilisateur.setProfil(profil);
        return utilisateurRepository.save(utilisateur);
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }
}
