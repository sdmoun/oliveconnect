package com.oliveconnect.utilisateur;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutCompte;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.security.dto.LoginRequest;
import com.oliveconnect.security.dto.RegisterAgriculteurRequest;
import com.oliveconnect.utilisateur.dto.ChangerMotDePasseRequest;
import com.oliveconnect.utilisateur.dto.CreateUtilisateurRequest;
import com.oliveconnect.utilisateur.dto.ReinitialiserMotDePasseRequest;
import com.oliveconnect.utilisateur.dto.UpdateUtilisateurAdminRequest;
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
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Écran admin « Comptes » (Partie 1) : création limitée au personnel, rôle
 * RESPONSABLE_PRESSOIR lié à un pressoir (diagramme : ResponsablePressoir "1"
 * --> "1" Pressoir), auto-protection de l'admin, et portée de GET /utilisateurs
 * restreinte pour un non-admin.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GestionComptesTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void admin_creeChefEquipe_201() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        CreateUtilisateurRequest request = new CreateUtilisateurRequest(
                "Dupont", "Jean", "chef-" + UUID.randomUUID() + "@oliveconnect.tn",
                "Passw0rd!2026", null, RoleUtilisateur.CHEF_EQUIPE, null, null, null);

        mockMvc.perform(post("/api/utilisateurs")
                        .header("Authorization", "Bearer " + token(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    @Test
    void admin_creeAgriculteur_400() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        CreateUtilisateurRequest request = new CreateUtilisateurRequest(
                "Nom", "Prenom", "agri-" + UUID.randomUUID() + "@oliveconnect.tn",
                "Passw0rd!2026", null, RoleUtilisateur.AGRICULTEUR, null, null, null);

        mockMvc.perform(post("/api/utilisateurs")
                        .header("Authorization", "Bearer " + token(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void admin_creeResponsablePressoirSansPressoirId_400() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        CreateUtilisateurRequest request = new CreateUtilisateurRequest(
                "Nom", "Prenom", "presso-" + UUID.randomUUID() + "@oliveconnect.tn",
                "Passw0rd!2026", null, RoleUtilisateur.RESPONSABLE_PRESSOIR, null, null, null);

        mockMvc.perform(post("/api/utilisateurs")
                        .header("Authorization", "Bearer " + token(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void admin_creeCompte_emailDejaUtilise_409() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        Utilisateur existant = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        CreateUtilisateurRequest request = new CreateUtilisateurRequest(
                "Nom", "Prenom", existant.getEmail(),
                "Passw0rd!2026", null, RoleUtilisateur.CHEF_EQUIPE, null, null, null);

        mockMvc.perform(post("/api/utilisateurs")
                        .header("Authorization", "Bearer " + token(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void nonAdmin_creeCompte_403() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        CreateUtilisateurRequest request = new CreateUtilisateurRequest(
                "Nom", "Prenom", "x-" + UUID.randomUUID() + "@oliveconnect.tn",
                "Passw0rd!2026", null, RoleUtilisateur.CHEF_EQUIPE, null, null, null);

        mockMvc.perform(post("/api/utilisateurs")
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonAdmin_modifieCompte_403() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur cible = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        UpdateUtilisateurAdminRequest request = new UpdateUtilisateurAdminRequest(
                "Nom", "Prenom", null, cible.getEmail(), RoleUtilisateur.CHEF_EQUIPE, null);

        mockMvc.perform(put("/api/utilisateurs/{id}", cible.getId())
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void admin_seDesactiveLuiMeme_409() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);

        mockMvc.perform(patch("/api/utilisateurs/{id}/desactiver", admin.getId())
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isConflict());
    }

    @Test
    void admin_retireSonPropreRoleAdministrateur_409() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        UpdateUtilisateurAdminRequest request = new UpdateUtilisateurAdminRequest(
                admin.getNom(), admin.getPrenom(), null, admin.getEmail(), RoleUtilisateur.RESPONSABLE_COLLECTE, null);

        mockMvc.perform(put("/api/utilisateurs/{id}", admin.getId())
                        .header("Authorization", "Bearer " + token(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void getUtilisateurs_nonAdmin_ignoreLesParametres_neRenvoieQueChefEquipeActifs() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chefActif = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur chefInactif = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        chefInactif.setActif(false);
        utilisateurRepository.save(chefInactif);
        Utilisateur autreAdmin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);

        String reponse = mockMvc.perform(get("/api/utilisateurs")
                        .param("role", "ADMINISTRATEUR")
                        .param("actif", "false")
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode tableau = objectMapper.readTree(reponse);
        Set<String> idsRenvoyes = new HashSet<>();
        for (JsonNode element : tableau) {
            idsRenvoyes.add(element.get("id").asText());
            assertTrue(element.get("role").asText().equals("CHEF_EQUIPE"));
            assertTrue(element.get("actif").asBoolean());
        }
        assertTrue(idsRenvoyes.contains(chefActif.getId()), "le chef actif doit apparaître");
        assertFalse(idsRenvoyes.contains(chefInactif.getId()), "le chef inactif ne doit pas apparaître");
        assertFalse(idsRenvoyes.contains(autreAdmin.getId()), "aucun administrateur ne doit apparaître");
    }

    /**
     * Après réinitialisation par un admin, le nouveau mot de passe doit
     * authentifier et l'ancien doit être refusé (le hash précédent n'est
     * plus valide une fois remplacé).
     */
    @Test
    void admin_reinitialiseMotDePasse_ancienRefuseNouveauAccepte() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        Utilisateur cible = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        String nouveauMotDePasse = "NouveauPass!2027";

        mockMvc.perform(patch("/api/utilisateurs/{id}/mot-de-passe", cible.getId())
                        .header("Authorization", "Bearer " + token(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReinitialiserMotDePasseRequest(nouveauMotDePasse))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(cible.getEmail(), "Passw0rd!2026"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(cible.getEmail(), nouveauMotDePasse))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    /**
     * Écran « Comptes » parties 2/3 : une inscription agriculteur est en
     * attente de validation — la connexion doit être refusée, avec un message
     * spécifique, uniquement après vérification du mot de passe.
     */
    @Test
    void inscription_compteEnAttente_connexionRefuseeAvecMessageDedie() throws Exception {
        String email = "agri-" + UUID.randomUUID() + "@oliveconnect.tn";
        mockMvc.perform(post("/api/auth/inscription")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterAgriculteurRequest("Nom", "Prenom", email, "Passw0rd!2026", null, null, null))))
                .andExpect(status().isCreated());

        String reponse = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "Passw0rd!2026"))))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertEquals("Compte en attente de validation par la coopérative",
                objectMapper.readTree(reponse).get("message").asText());
    }

    @Test
    void inscription_apresValidationParAdmin_connexionReussit() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        String email = "agri-" + UUID.randomUUID() + "@oliveconnect.tn";
        String reponseInscription = mockMvc.perform(post("/api/auth/inscription")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterAgriculteurRequest("Nom", "Prenom", email, "Passw0rd!2026", null, null, null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String idAgriculteur = objectMapper.readTree(reponseInscription).get("id").asText();

        mockMvc.perform(patch("/api/utilisateurs/{id}/valider", idAgriculteur)
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "Passw0rd!2026"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    /** Anti-énumération : un mot de passe faux donne toujours le même message, compte en attente ou non. */
    @Test
    void connexion_mauvaisMotDePasseSurCompteEnAttente_messageGenerique() throws Exception {
        String email = "agri-" + UUID.randomUUID() + "@oliveconnect.tn";
        mockMvc.perform(post("/api/auth/inscription")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterAgriculteurRequest("Nom", "Prenom", email, "Passw0rd!2026", null, null, null))))
                .andExpect(status().isCreated());

        String reponse = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "MauvaisMotDePasse!2026"))))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertEquals("Email ou mot de passe incorrect", objectMapper.readTree(reponse).get("message").asText());
    }

    @Test
    void changerMonMotDePasse_mauvaisAncien_400() throws Exception {
        Utilisateur utilisateur = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);

        mockMvc.perform(patch("/api/utilisateurs/moi/mot-de-passe")
                        .header("Authorization", "Bearer " + token(utilisateur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangerMotDePasseRequest("MauvaisAncien!2026", "NouveauPass!2027"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changerMonMotDePasse_bonAncien_nouveauFonctionne() throws Exception {
        Utilisateur utilisateur = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        String nouveauMotDePasse = "NouveauPass!2027";

        mockMvc.perform(patch("/api/utilisateurs/moi/mot-de-passe")
                        .header("Authorization", "Bearer " + token(utilisateur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangerMotDePasseRequest("Passw0rd!2026", nouveauMotDePasse))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(utilisateur.getEmail(), nouveauMotDePasse))))
                .andExpect(status().isOk());
    }

    /**
     * Écran « Mon profil » : le DTO n'a pas de champ rôle, donc même une
     * requête qui tente d'en injecter un (ignoré ou rejeté selon Jackson) ne
     * doit jamais changer le rôle en base.
     */
    @Test
    void modifierMonProfil_tentativeChangerRole_roleInchangeEnBase() throws Exception {
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        String corps = "{\"nom\":\"NouveauNom\",\"prenom\":\"NouveauPrenom\",\"telephone\":\"12345678\","
                + "\"role\":\"ADMINISTRATEUR\"}";

        mockMvc.perform(put("/api/utilisateurs/moi")
                        .header("Authorization", "Bearer " + token(chef))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps));

        Utilisateur apres = utilisateurRepository.findById(chef.getId()).orElseThrow();
        assertEquals(RoleUtilisateur.CHEF_EQUIPE, apres.getRole(), "le rôle ne doit jamais changer via /utilisateurs/moi");
    }

    /**
     * Invariant : un compte actif ne doit jamais rester EN_ATTENTE/REFUSE.
     * L'activation générique (/activer), pas seulement /valider, doit donc
     * aussi faire repasser statutCompte à VALIDE.
     */
    @Test
    void activerGenerique_surDemandeEnAttente_remetStatutCompteValide() throws Exception {
        Utilisateur admin = creerUtilisateur(RoleUtilisateur.ADMINISTRATEUR);
        Utilisateur demande = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        demande.setActif(false);
        demande.setStatutCompte(StatutCompte.EN_ATTENTE);
        utilisateurRepository.save(demande);

        mockMvc.perform(patch("/api/utilisateurs/{id}/activer", demande.getId())
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isNoContent());

        Utilisateur apres = utilisateurRepository.findById(demande.getId()).orElseThrow();
        assertTrue(apres.isActif());
        assertEquals(StatutCompte.VALIDE, apres.getStatutCompte(),
                "activer un compte, même par le bouton générique, doit le faire sortir de EN_ATTENTE/REFUSE");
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
}
