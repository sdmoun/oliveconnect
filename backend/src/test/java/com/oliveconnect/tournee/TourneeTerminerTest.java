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
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fin de tournée : récoltes TERMINEE avec leur quantité propre, verger qui suit
 * (EN_COURS_RECOLTE au démarrage, RECOLTE à la fin — sauf s'il a encore une récolte
 * active ailleurs), total de la tournée recalculé comme somme des récoltes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TourneeTerminerTest {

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

    @Test
    void demarrer_vergerPasseEnCoursRecolte() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTourneePlanifiee(responsable.getId(), chef.getId(), List.of(recolte.getId()));

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef)))
                .andExpect(status().isOk());

        assertEquals(StatutVerger.EN_COURS_RECOLTE, vergerRepository.findById(verger.getId()).orElseThrow().getStatut());
    }

    @Test
    void terminer_recoltesTermineesVergerRecolteTotalCorrect() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte1 = creerRecolte(agriculteur.getId(), verger.getId());
        Recolte recolte2 = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTourneeEnCours(responsable.getId(), chef.getId(),
                List.of(recolte1.getId(), recolte2.getId()));

        String corps = String.format(
                "{\"quantites\":[{\"recolteId\":\"%s\",\"quantiteRecoltee\":40.0},"
                        + "{\"recolteId\":\"%s\",\"quantiteRecoltee\":60.0}]}",
                recolte1.getId(), recolte2.getId());

        mockMvc.perform(patch("/api/tournees/{id}/terminer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isOk());

        Recolte recolte1Apres = recolteRepository.findById(recolte1.getId()).orElseThrow();
        Recolte recolte2Apres = recolteRepository.findById(recolte2.getId()).orElseThrow();
        assertEquals(StatutRecolte.TERMINEE, recolte1Apres.getStatut());
        assertEquals(StatutRecolte.TERMINEE, recolte2Apres.getStatut());
        assertEquals(40.0, recolte1Apres.getQuantiteRecoltee());
        assertEquals(60.0, recolte2Apres.getQuantiteRecoltee());
        assertEquals(StatutVerger.RECOLTE, vergerRepository.findById(verger.getId()).orElseThrow().getStatut());
        assertEquals(100.0, tourneeRepository.findById(tournee.getId()).orElseThrow().getQuantiteTotaleRecoltee());
    }

    @Test
    void terminer_sansQuantitePourUneRecolte_400() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTourneeEnCours(responsable.getId(), chef.getId(), List.of(recolte.getId()));

        mockMvc.perform(patch("/api/tournees/{id}/terminer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantites\":[]}"))
                .andExpect(status().isBadRequest());
    }

    /**
     * Un même verger a deux récoltes, chacune dans une tournée différente, toutes deux
     * EN_COURS. Terminer la première ne doit pas renvoyer le verger en RECOLTE : la
     * seconde récolte (autre tournée) est encore EN_COURS.
     */
    @Test
    void terminer_vergerAvecAutreTourneeEnCours_resteEnCoursRecolte() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefA = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur chefB = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolteA = creerRecolte(agriculteur.getId(), verger.getId());
        Recolte recolteB = creerRecolte(agriculteur.getId(), verger.getId());
        recolteB.setStatut(StatutRecolte.EN_COURS);
        recolteRepository.save(recolteB);
        Tournee tourneeA = creerTourneeEnCours(responsable.getId(), chefA.getId(), List.of(recolteA.getId()));
        creerTourneeEnCours(responsable.getId(), chefB.getId(), List.of(recolteB.getId()));

        String corps = String.format(
                "{\"quantites\":[{\"recolteId\":\"%s\",\"quantiteRecoltee\":40.0}]}", recolteA.getId());

        mockMvc.perform(patch("/api/tournees/{id}/terminer", tourneeA.getId())
                        .header("Authorization", "Bearer " + token(chefA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isOk());

        assertEquals(StatutVerger.EN_COURS_RECOLTE, vergerRepository.findById(verger.getId()).orElseThrow().getStatut());
    }

    /**
     * Simule un rejeu après échec partiel : sans @Transactional, si l'écriture d'une
     * récolte réussit mais qu'une erreur survient avant la sauvegarde finale de la
     * tournée (qui a lieu en dernier), la tournée reste EN_COURS et le chef peut
     * renvoyer la même requête. La récolte déjà TERMINEE (avec la même quantité) ne
     * doit pas faire échouer ce rejeu.
     */
    @Test
    void terminer_recolteDejaTermineeAvecMemeQuantite_rejouableSansErreur() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte1 = creerRecolte(agriculteur.getId(), verger.getId());
        Recolte recolte2 = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTourneeEnCours(responsable.getId(), chef.getId(),
                List.of(recolte1.getId(), recolte2.getId()));

        // Simule la première tentative, interrompue après avoir terminé recolte1 mais
        // avant la sauvegarde finale de la tournée (toujours EN_COURS en base).
        recolteService.terminer(recolte1.getId(), 40.0);

        String corps = String.format(
                "{\"quantites\":[{\"recolteId\":\"%s\",\"quantiteRecoltee\":40.0},"
                        + "{\"recolteId\":\"%s\",\"quantiteRecoltee\":60.0}]}",
                recolte1.getId(), recolte2.getId());

        mockMvc.perform(patch("/api/tournees/{id}/terminer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isOk());

        assertEquals(StatutRecolte.TERMINEE, recolteRepository.findById(recolte1.getId()).orElseThrow().getStatut());
        assertEquals(40.0, recolteRepository.findById(recolte1.getId()).orElseThrow().getQuantiteRecoltee());
        assertEquals(StatutRecolte.TERMINEE, recolteRepository.findById(recolte2.getId()).orElseThrow().getStatut());
        assertEquals(StatutTournee.TERMINEE, tourneeRepository.findById(tournee.getId()).orElseThrow().getStatut());
        assertEquals(100.0, tourneeRepository.findById(tournee.getId()).orElseThrow().getQuantiteTotaleRecoltee());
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
        verger.setParcelles(List.of(creerParcelle()));
        return vergerRepository.save(verger);
    }

    private Parcelle creerParcelle() {
        Parcelle parcelle = new Parcelle();
        parcelle.setId(UUID.randomUUID().toString());
        parcelle.setNom("Parcelle 1");
        parcelle.setSuperficie(1.0);
        parcelle.setNombreArbres(50);
        return parcelle;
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
