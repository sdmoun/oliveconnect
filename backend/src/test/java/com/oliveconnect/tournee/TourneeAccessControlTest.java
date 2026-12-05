package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutTournee;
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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * « Mes tournées » n'a de sens que pour un CHEF_EQUIPE (il filtre par
 * chefEquipeId) : un ADMINISTRATEUR n'en est jamais un, l'écran lui serait
 * donc toujours vide — corrigé en retirant ADMINISTRATEUR du @PreAuthorize
 * (il garde un accès complet via GET /api/tournees, voir le nouvel écran
 * « Tournées »). Vérifie aussi qu'on ne peut annuler qu'une tournée
 * PLANIFIEE, pas une tournée déjà EN_COURS.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TourneeAccessControlTest {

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
    void mesTournees_chefEquipe_200() throws Exception {
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);

        mockMvc.perform(get("/api/tournees/mes-tournees")
                        .header("Authorization", "Bearer " + token(chef)))
                .andExpect(status().isOk());
    }

    @Test
    void mesTournees_administrateur_403() throws Exception {
        Utilisateur administrateur = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);

        mockMvc.perform(get("/api/tournees/mes-tournees")
                        .header("Authorization", "Bearer " + token(administrateur)))
                .andExpect(status().isForbidden());
    }

    @Test
    void annuler_tourneeEnCours_409() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Tournee tournee = creerTourneeEnCours(responsable.getId());

        mockMvc.perform(patch("/api/tournees/{id}/annuler", tournee.getId())
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isConflict());
    }

    @Test
    void demarrer_chefProprietaire_200() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefA = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Tournee tournee = creerTourneePlanifiee(responsable.getId(), chefA.getId());

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chefA)))
                .andExpect(status().isOk());
    }

    @Test
    void demarrer_chefNonProprietaire_403() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefA = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur chefB = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Tournee tournee = creerTourneePlanifiee(responsable.getId(), chefA.getId());

        mockMvc.perform(patch("/api/tournees/{id}/demarrer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chefB)))
                .andExpect(status().isForbidden());
    }

    @Test
    void mettreAJourAvancement_chefNonProprietaire_403() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefA = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur chefB = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Tournee tournee = creerTourneeEnCours(responsable.getId(), chefA.getId());

        mockMvc.perform(patch("/api/tournees/{id}/avancement", tournee.getId())
                        .header("Authorization", "Bearer " + token(chefB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avancement\":0.5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void terminer_chefNonProprietaire_403() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefA = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur chefB = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Tournee tournee = creerTourneeEnCours(responsable.getId(), chefA.getId());

        mockMvc.perform(patch("/api/tournees/{id}/terminer", tournee.getId())
                        .header("Authorization", "Bearer " + token(chefB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantites\":[{\"recolteId\":\"peu-importe\",\"quantiteRecoltee\":10}]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void findById_chefNonProprietaire_403() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefA = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur chefB = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Tournee tournee = creerTourneePlanifiee(responsable.getId(), chefA.getId());

        mockMvc.perform(get("/api/tournees/{id}", tournee.getId())
                        .header("Authorization", "Bearer " + token(chefB)))
                .andExpect(status().isForbidden());
    }

    @Test
    void findById_responsableCollecte_200SurTourneeDontIlNestPasChef() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefA = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Tournee tournee = creerTourneePlanifiee(responsable.getId(), chefA.getId());

        mockMvc.perform(get("/api/tournees/{id}", tournee.getId())
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk());
    }

    @Test
    void findAll_responsablePressoir_403() throws Exception {
        // Moindre privilège : ce rôle n'a pas accès à la vue complète (récoltes, ressources
        // affectées) réservée à RESPONSABLE_COLLECTE/RESPONSABLE_LOGISTIQUE/ADMINISTRATEUR —
        // voir /api/tournees/recevables pour son propre endpoint minimal, ci-dessous.
        Utilisateur responsablePressoir = creerUtilisateur(RoleUtilisateur.RESPONSABLE_PRESSOIR);

        mockMvc.perform(get("/api/tournees")
                        .header("Authorization", "Bearer " + token(responsablePressoir)))
                .andExpect(status().isForbidden());
    }

    @Test
    void findAll_agriculteur_403() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);

        mockMvc.perform(get("/api/tournees")
                        .header("Authorization", "Bearer " + token(agriculteur)))
                .andExpect(status().isForbidden());
    }

    @Test
    void recevables_responsablePressoir_200() throws Exception {
        // Endpoint minimal dédié : alimente la liste déroulante des tournées sur l'écran
        // « Réceptions au pressoir » sans ouvrir la vue complète GET /api/tournees.
        Utilisateur responsablePressoir = creerUtilisateur(RoleUtilisateur.RESPONSABLE_PRESSOIR);

        mockMvc.perform(get("/api/tournees/recevables")
                        .header("Authorization", "Bearer " + token(responsablePressoir)))
                .andExpect(status().isOk());
    }

    @Test
    void recevables_agriculteur_403() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);

        mockMvc.perform(get("/api/tournees/recevables")
                        .header("Authorization", "Bearer " + token(agriculteur)))
                .andExpect(status().isForbidden());
    }

    @Test
    void findAllRecoltes_chefEquipe_403() throws Exception {
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);

        mockMvc.perform(get("/api/recoltes")
                        .header("Authorization", "Bearer " + token(chef)))
                .andExpect(status().isForbidden());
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

    private Tournee creerTourneeEnCours(String responsableId) {
        return creerTourneeEnCours(responsableId, "chef-1");
    }

    private Tournee creerTourneeEnCours(String responsableId, String chefEquipeId) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setResponsableCollecteId(responsableId);
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setStatut(StatutTournee.EN_COURS);
        return tourneeRepository.save(tournee);
    }

    private Tournee creerTourneePlanifiee(String responsableId, String chefEquipeId) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setResponsableCollecteId(responsableId);
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setStatut(StatutTournee.PLANIFIEE);
        return tourneeRepository.save(tournee);
    }
}
