package com.oliveconnect.pressoir;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.QualiteOlive;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.pressoir.service.PressoirService;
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
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Règles de la réception au pressoir (point 1 de la session du 04/12) : statut de
 * la tournée, appartenance de la benne à cette tournée, capacité restante du
 * pressoir — les trois sont vérifiées avant tout enregistrement, avec un refus 409
 * et un message explicite dans chaque cas (ReceptionPressoirService.enregistrer).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReceptionPressoirReglesTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PressoirRepository pressoirRepository;
    @Autowired
    private PressoirService pressoirService;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void reception_tourneePlanifiee_409() throws Exception {
        Pressoir pressoir = creerPressoir(1000.0);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        Ressource benne = creerBenne();
        Tournee tournee = creerTournee(StatutTournee.PLANIFIEE, benne.getId());

        String reponse = perform(pressoir.getId(), responsable, tournee.getId(), benne.getId(), 100.0)
                .andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();

        assertTrue(reponse.contains("EN_COURS ou TERMINEE"), "le message doit expliciter la règle de statut");
    }

    @Test
    void reception_benneNonAffecteeALaTournee_409() throws Exception {
        Pressoir pressoir = creerPressoir(1000.0);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        Ressource benneAffectee = creerBenne();
        Ressource autreBenne = creerBenne();
        Tournee tournee = creerTournee(StatutTournee.EN_COURS, benneAffectee.getId());

        String reponse = perform(pressoir.getId(), responsable, tournee.getId(), autreBenne.getId(), 100.0)
                .andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();

        assertTrue(reponse.contains("n'est pas affectée"), "le message doit expliciter la règle d'affectation");
    }

    @Test
    void reception_capaciteRestanteDepassee_409() throws Exception {
        Pressoir pressoir = creerPressoir(50.0);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        Ressource benne = creerBenne();
        Tournee tournee = creerTournee(StatutTournee.EN_COURS, benne.getId());

        String reponse = perform(pressoir.getId(), responsable, tournee.getId(), benne.getId(), 100.0)
                .andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();

        assertTrue(reponse.contains("50") && reponse.contains("100"),
                "le message doit indiquer la capacité disponible et le poids demandé");
    }

    @Test
    void reception_tourneeEnCoursEtBenneAffectee_chargeDuJourIncrementee() throws Exception {
        Pressoir pressoir = creerPressoir(1000.0);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        Ressource benne = creerBenne();
        Tournee tournee = creerTournee(StatutTournee.EN_COURS, benne.getId());

        perform(pressoir.getId(), responsable, tournee.getId(), benne.getId(), 150.0)
                .andExpect(status().isCreated());

        LocalDate aujourdhui = FuseauMetier.jour(Instant.now());
        assertEquals(150.0, pressoirService.poidsRecu(pressoir.getId(), aujourdhui), 0.001);
        assertEquals(850.0, pressoirService.vueDuJour(pressoir.getId(), aujourdhui).capaciteRestanteDuJour(), 0.001);
    }

    @Test
    void reception_tourneeTerminee_autorisee() throws Exception {
        Pressoir pressoir = creerPressoir(1000.0);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        Ressource benne = creerBenne();
        Tournee tournee = creerTournee(StatutTournee.TERMINEE, benne.getId());

        perform(pressoir.getId(), responsable, tournee.getId(), benne.getId(), 100.0)
                .andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions perform(
            String pressoirId, Utilisateur responsable, String tourneeId, String benneId, double poids
    ) throws Exception {
        CreateReceptionRequest request = new CreateReceptionRequest(tourneeId, benneId, poids, QualiteOlive.EXTRA);
        return mockMvc.perform(post("/api/pressoirs/{id}/receptions", pressoirId)
                .header("Authorization", "Bearer " + token(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private Pressoir creerPressoir(double capacite) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom("Pressoir-" + UUID.randomUUID());
        pressoir.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        pressoir.setCapaciteJournaliere(capacite);
        return pressoirRepository.save(pressoir);
    }

    private Ressource creerBenne() {
        Ressource ressource = new Ressource();
        ressource.setType(TypeRessource.BENNE);
        ressource.setLibelle("Benne-" + UUID.randomUUID());
        return ressourceRepository.save(ressource);
    }

    private Tournee creerTournee(StatutTournee statut, String benneId) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setStatut(statut);
        tournee.setRessourcesAffectees(
                List.of(new AffectationRessource(benneId, TypeRessource.BENNE, Instant.now(), Instant.now())));
        return tourneeRepository.save(tournee);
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
