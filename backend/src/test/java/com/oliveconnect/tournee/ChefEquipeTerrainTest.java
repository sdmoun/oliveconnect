package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.recolte.service.RecolteService;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcours du chef d'équipe sur le terrain : avancement et quantités progressives,
 * statut des vergers de SA tournée, puis clôture — une tournée terminée est figée.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChefEquipeTerrainTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private RecolteService recolteService;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void parcoursComplet_avancementStatutVerger_puisClotureFigeTout() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTourneePlanifiee(responsable.getId(), chef.getId(), List.of(recolte.getId()));
        String jeton = "Bearer " + token(chef);

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId()).header("Authorization", jeton))
                .andExpect(status().isOk());

        // Saisie progressive : 40 kg à mi-parcours.
        mockMvc.perform(patch("/api/tournees/{id}/avancement", tournee.getId()).header("Authorization", jeton)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avancement\":0.5,\"quantites\":[{\"recolteId\":\"%s\",\"quantiteRecoltee\":40}]}"
                                .formatted(recolte.getId())))
                .andExpect(status().isOk());

        // Pluie : le chef signale un problème sur le verger, puis la récolte reprend.
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), verger.getId())
                        .header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"PROBLEME_SIGNALE\",\"motif\":\"Pluie\"}"))
                .andExpect(status().isOk());
        assertEquals(StatutVerger.PROBLEME_SIGNALE, vergerRepository.findById(verger.getId()).orElseThrow().getStatut());
        assertTrue(notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(responsable.getId()).stream()
                        .anyMatch(n -> n.getTypeEvenement().equals("PROBLEME_TERRAIN") && n.getMessage().contains("Pluie")),
                "les responsables de collecte sont prévenus, avec le motif");
        assertTrue(notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(agriculteur.getId()).stream()
                        .anyMatch(n -> n.getTypeEvenement().equals("PROBLEME_TERRAIN")),
                "l'agriculteur apprend pourquoi sa récolte est interrompue");

        // Problème signalé sans motif : refusé (rien d'exploitable dans la notification).
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), verger.getId())
                        .header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"PROBLEME_SIGNALE\"}"))
                .andExpect(status().isBadRequest());

        // Reprise : les responsables sont prévenus que c'est réglé.
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), verger.getId())
                        .header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"EN_COURS_RECOLTE\"}"))
                .andExpect(status().isOk());
        assertTrue(notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(responsable.getId()).stream()
                .anyMatch(n -> n.getTypeEvenement().equals("REPRISE_RECOLTE")));
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), verger.getId())
                        .header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"PROBLEME_SIGNALE\",\"motif\":\"Pluie\"}"))
                .andExpect(status().isOk());

        // L'écran « Mes tournées » retrouve la quantité saisie et le statut du verger.
        mockMvc.perform(get("/api/tournees/mes-tournees").header("Authorization", jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].recoltes[0].quantiteRecoltee").value(40.0))
                .andExpect(jsonPath("$[0].recoltes[0].vergerStatut").value("PROBLEME_SIGNALE"))
                .andExpect(jsonPath("$[0].recoltes[0].vergerId").value(verger.getId()));

        mockMvc.perform(patch("/api/tournees/{id}/terminer", tournee.getId()).header("Authorization", jeton)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantites\":[{\"recolteId\":\"%s\",\"quantiteRecoltee\":95}]}".formatted(recolte.getId())))
                .andExpect(status().isOk());
        assertEquals(StatutVerger.RECOLTE, vergerRepository.findById(verger.getId()).orElseThrow().getStatut());

        // Clôturée : plus rien ne bouge, avec un message explicite.
        mockMvc.perform(patch("/api/tournees/{id}/avancement", tournee.getId()).header("Authorization", jeton)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avancement\":0.2,\"quantites\":[{\"recolteId\":\"%s\",\"quantiteRecoltee\":10}]}"
                                .formatted(recolte.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("plus aucune modification")));
        mockMvc.perform(patch("/api/tournees/{id}/terminer", tournee.getId()).header("Authorization", jeton)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantites\":[{\"recolteId\":\"%s\",\"quantiteRecoltee\":10}]}".formatted(recolte.getId())))
                .andExpect(status().isConflict());
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), verger.getId())
                        .header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"PROBLEME_SIGNALE\",\"motif\":\"Pluie\"}"))
                .andExpect(status().isConflict());

        assertEquals(95.0, recolteRepository.findById(recolte.getId()).orElseThrow().getQuantiteRecoltee());
        assertEquals(1.0, tourneeRepository.findById(tournee.getId()).orElseThrow().getAvancement());
        assertEquals(StatutVerger.RECOLTE, vergerRepository.findById(verger.getId()).orElseThrow().getStatut());
    }

    @Test
    void statutVerger_horsDeSaTourneeOuStatutReserve_refuse() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur autreChef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Verger autreVerger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTourneeEnCours(responsable.getId(), chef.getId(), List.of(recolte.getId()));

        // Verger qui n'appartient pas à la tournée.
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), autreVerger.getId())
                        .header("Authorization", "Bearer " + token(chef)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"PROBLEME_SIGNALE\",\"motif\":\"Pluie\"}"))
                .andExpect(status().isBadRequest());
        // « Récolté » est réservé à la fin de tournée.
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), verger.getId())
                        .header("Authorization", "Bearer " + token(chef)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"RECOLTE\"}"))
                .andExpect(status().isBadRequest());
        // Tournée d'un autre chef.
        mockMvc.perform(patch("/api/tournees/{id}/vergers/{v}/statut", tournee.getId(), verger.getId())
                        .header("Authorization", "Bearer " + token(autreChef)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statut\":\"PROBLEME_SIGNALE\",\"motif\":\"Pluie\"}"))
                .andExpect(status().isForbidden());
        // L'ancienne route générique n'est plus ouverte au chef (moindre privilège).
        mockMvc.perform(patch("/api/vergers/{id}/statut", autreVerger.getId()).param("statut", "RECOLTE")
                        .header("Authorization", "Bearer " + token(chef)))
                .andExpect(status().isForbidden());

        assertEquals(StatutVerger.EN_ATTENTE, vergerRepository.findById(verger.getId()).orElseThrow().getStatut());
        assertEquals(StatutVerger.EN_ATTENTE, vergerRepository.findById(autreVerger.getId()).orElseThrow().getStatut());
    }

    /** La notification « tournée assignée » est vérifiée dans TourneePlanifierTransactionTest (planifier exige un replica set). */
    @Test
    void chefEquipe_notifieQuandSaTourneeEstAnnulee() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTourneePlanifiee(responsable.getId(), chef.getId(), List.of(recolte.getId()));

        mockMvc.perform(patch("/api/tournees/{id}/annuler", tournee.getId())
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk());

        List<Notification> recues = notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(chef.getId());
        assertTrue(recues.stream().anyMatch(n -> n.getTypeEvenement().equals("TOURNEE_ANNULEE")),
                "le chef apprend que sa tournée est annulée");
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
        verger.setNom("Verger-" + UUID.randomUUID());
        verger.setAgriculteurId(agriculteurId);
        verger.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        verger.setSuperficie(3.0);
        verger.setStatut(StatutVerger.EN_ATTENTE);
        verger.setDateCreation(Instant.now());
        return vergerRepository.save(verger);
    }


    private Recolte creerRecolte(String agriculteurId, String vergerId) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(vergerId);
        recolte.setAgriculteurId(agriculteurId);
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(StatutRecolte.PLANIFIEE);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(100.0);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private Tournee creerTourneePlanifiee(String responsableId, String chefEquipeId, List<String> recolteIds) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setResponsableCollecteId(responsableId);
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setStatut(StatutTournee.PLANIFIEE);
        tournee.setRecolteIds(recolteIds);
        return tourneeRepository.save(tournee);
    }

    private Tournee creerTourneeEnCours(String responsableId, String chefEquipeId, List<String> recolteIds) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setResponsableCollecteId(responsableId);
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setStatut(StatutTournee.EN_COURS);
        tournee.setRecolteIds(recolteIds);
        return tourneeRepository.save(tournee);
    }
}
