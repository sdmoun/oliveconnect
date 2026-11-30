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
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setResponsableCollecteId(responsableId);
        tournee.setChefEquipeId("chef-1");
        tournee.setStatut(StatutTournee.EN_COURS);
        return tourneeRepository.save(tournee);
    }
}
