package com.oliveconnect.alerte;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.alerte.entity.VergerSnapshot;
import com.oliveconnect.alerte.repository.AlerteVergerRepository;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Une alerte MATURITE_OPTIMALE propose au responsable de collecte de valider
 * directement les récoltes DEMANDEE du verger concerné (point 2 de la session du
 * 04/12) : seules les récoltes en attente de CE verger, jamais déjà validées,
 * doivent apparaître.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AlerteRecoltesEnAttenteTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AlerteVergerRepository alerteRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void recoltesEnAttente_neRenvoieQueLesDemandeesDuVergerDeLAlerte() throws Exception {
        String vergerCible = "verger-" + UUID.randomUUID();
        String autreVerger = "verger-" + UUID.randomUUID();
        Recolte demandeeCible = creerRecolte(vergerCible, StatutRecolte.DEMANDEE);
        creerRecolte(vergerCible, StatutRecolte.VALIDEE);
        creerRecolte(autreVerger, StatutRecolte.DEMANDEE);

        AlerteVerger alerte = creerAlerteMaturiteOptimale(vergerCible);
        Utilisateur responsable = creerResponsableCollecte();

        mockMvc.perform(get("/api/alertes/{id}/recoltes-en-attente", alerte.getId())
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(demandeeCible.getId()));
    }

    private Recolte creerRecolte(String vergerId, StatutRecolte statut) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(vergerId);
        recolte.setAgriculteurId("agriculteur-" + UUID.randomUUID());
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(statut);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(100.0);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private AlerteVerger creerAlerteMaturiteOptimale(String vergerId) {
        AlerteVerger alerte = new AlerteVerger();
        alerte.setVergerId(vergerId);
        alerte.setVergerSnapshot(new VergerSnapshot("Verger test", new GeoJsonPoint(10.5, 34.7)));
        alerte.setAgriculteurId("agriculteur-" + UUID.randomUUID());
        alerte.setType(TypeAlerte.MATURITE_OPTIMALE);
        alerte.setDescription("Maturité optimale atteinte");
        alerte.setGeolocalisation(new GeoJsonPoint(10.5, 34.7));
        alerte.setStatut(StatutAlerte.NOUVELLE);
        return alerteRepository.save(alerte);
    }

    private Utilisateur creerResponsableCollecte() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("responsable-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(RoleUtilisateur.RESPONSABLE_COLLECTE);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        return utilisateurRepository.save(utilisateur);
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }
}
