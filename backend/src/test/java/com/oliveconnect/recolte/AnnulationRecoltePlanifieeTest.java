package com.oliveconnect.recolte;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Bug corrigé : une récolte planifiée puis annulée par l'agriculteur restait dans
 * tournees.recolteIds et repassait EN_COURS au démarrage de la tournée.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnnulationRecoltePlanifieeTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private Utilisateur agriculteur;
    private Utilisateur chefEquipe;
    private Recolte annulee;
    private Recolte conservee;
    private Tournee tournee;

    @BeforeEach
    void setUp() {
        agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        chefEquipe = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());

        annulee = creerRecoltePlanifiee(verger);
        conservee = creerRecoltePlanifiee(verger);

        tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setChefEquipeId(chefEquipe.getId());
        tournee.setStatut(StatutTournee.PLANIFIEE);
        tournee.setRecolteIds(new ArrayList<>(List.of(annulee.getId(), conservee.getId())));
        tournee = tourneeRepository.save(tournee);

        annulee.setTourneeId(tournee.getId());
        conservee.setTourneeId(tournee.getId());
        recolteRepository.saveAll(List.of(annulee, conservee));
    }

    @Test
    void annulation_retireLaRecolteDeLaTournee_desDeuxCotes() throws Exception {
        annulerParLAgriculteur();

        Tournee apres = tourneeRepository.findById(tournee.getId()).orElseThrow();
        assertEquals(List.of(conservee.getId()), apres.getRecolteIds(), "seule la récolte conservée reste dans la tournée");
        Recolte recolte = recolteRepository.findById(annulee.getId()).orElseThrow();
        assertEquals(StatutRecolte.ANNULEE, recolte.getStatut());
        assertNull(recolte.getTourneeId(), "la récolte annulée ne pointe plus vers la tournée");
    }

    @Test
    void demarrageTournee_neFaitPasRevivreLaRecolteAnnulee() throws Exception {
        annulerParLAgriculteur();

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chefEquipe)))
                .andExpect(status().isOk());

        assertEquals(StatutRecolte.ANNULEE, recolteRepository.findById(annulee.getId()).orElseThrow().getStatut(),
                "avant la correction, elle repassait EN_COURS");
        assertEquals(StatutRecolte.EN_COURS, recolteRepository.findById(conservee.getId()).orElseThrow().getStatut());
    }

    @Test
    void gardeFou_demarrageAvecRecolteAnnuleeEncoreListee_refuse() throws Exception {
        // Incohérence simulée (données d'avant la correction) : le garde-fou refuse
        // de démarrer plutôt que de faire revivre la récolte.
        annulee.setStatut(StatutRecolte.ANNULEE);
        recolteRepository.save(annulee);

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chefEquipe)))
                .andExpect(status().isConflict());

        assertEquals(StatutRecolte.ANNULEE, recolteRepository.findById(annulee.getId()).orElseThrow().getStatut());
        assertTrue(tourneeRepository.findById(tournee.getId()).orElseThrow().getStatut() == StatutTournee.PLANIFIEE);
    }

    private void annulerParLAgriculteur() throws Exception {
        mockMvc.perform(patch("/api/recoltes/{id}/annuler", annulee.getId())
                        .header("Authorization", "Bearer " + token(agriculteur)))
                .andExpect(status().isOk());
    }

    private Recolte creerRecoltePlanifiee(Verger verger) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(verger.getId());
        recolte.setAgriculteurId(agriculteur.getId());
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(StatutRecolte.PLANIFIEE);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(100);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }

    private Utilisateur creerUtilisateur(RoleUtilisateur role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("annul-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(role);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }

    private Verger creerVerger(String agriculteurId) {
        Verger v = new Verger();
        v.setNom("Verger annulation " + UUID.randomUUID().toString().substring(0, 4));
        v.setAgriculteurId(agriculteurId);
        v.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        v.setSuperficie(2.0);
        v.setStatut(StatutVerger.EN_ATTENTE);
        v.setDateCreation(Instant.now());
        return vergerRepository.save(v);
    }
}
