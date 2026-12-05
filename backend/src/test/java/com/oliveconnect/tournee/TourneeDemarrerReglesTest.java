package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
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
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Règle ajoutée suite à la session du 05/12 : seule une tournée dont le jour prévu
 * (dateTournee, fuseau Africa/Tunis) est atteint peut démarrer — avant, aucune garde de
 * date n'existait sur demarrer()/terminer(), ce qui laissait des scripts de données (ou un
 * chef d'équipe) démarrer/terminer une tournée plusieurs jours avant sa date prévue.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TourneeDemarrerReglesTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void demarrer_dateFuture_409() throws Exception {
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Instant demain = LocalDate.now(FuseauMetier.ZONE).plusDays(1).atStartOfDay(FuseauMetier.ZONE).toInstant();
        Tournee tournee = creerTourneePlanifiee(chef.getId(), demain);

        String reponse = mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef)))
                .andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();

        assertTrue(reponse.contains("ne peut pas démarrer avant cette date"));
    }

    @Test
    void demarrer_dateAujourdhui_200() throws Exception {
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Instant aujourdhui = LocalDate.now(FuseauMetier.ZONE).atStartOfDay(FuseauMetier.ZONE).toInstant();
        Tournee tournee = creerTourneePlanifiee(chef.getId(), aujourdhui);

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef)))
                .andExpect(status().isOk());
    }

    @Test
    void demarrer_datePassee_200() throws Exception {
        // Une tournée planifiée en retard (jamais démarrée à temps) doit rester démarrable
        // — la règle interdit seulement d'être EN AVANCE sur sa date, pas en retard.
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Instant hier = LocalDate.now(FuseauMetier.ZONE).minusDays(1).atStartOfDay(FuseauMetier.ZONE).toInstant();
        Tournee tournee = creerTourneePlanifiee(chef.getId(), hier);

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef)))
                .andExpect(status().isOk());
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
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

    private Tournee creerTourneePlanifiee(String chefEquipeId, Instant dateTournee) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(dateTournee);
        tournee.setResponsableCollecteId("responsable-1");
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setStatut(StatutTournee.PLANIFIEE);
        return tourneeRepository.save(tournee);
    }
}
