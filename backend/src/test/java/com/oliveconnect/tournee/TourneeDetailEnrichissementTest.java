package com.oliveconnect.tournee;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RESPONSABLE_LOGISTIQUE n'a plus besoin de GET /api/recoltes (toujours
 * interdit) : l'écran « Tournées » utilise désormais GET /api/tournees seul,
 * qui renvoie une vue déjà enrichie (chef, récoltes avec verger/agriculteur,
 * ressources) — assemblée côté serveur par TourneeService, pas par le
 * frontend via plusieurs appels.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TourneeDetailEnrichissementTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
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

    @Test
    void responsableLogistique_403SurRecoltes_200SurTourneesAvecNomsEnrichis() throws Exception {
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Utilisateur logistique = creerUtilisateur(RoleUtilisateur.RESPONSABLE_LOGISTIQUE);

        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId());
        Tournee tournee = creerTournee(chef.getId(), recolte.getId());

        String tokenLogistique = token(logistique);

        mockMvc.perform(get("/api/recoltes").header("Authorization", "Bearer " + tokenLogistique))
                .andExpect(status().isForbidden());

        String reponse = mockMvc.perform(get("/api/tournees").header("Authorization", "Bearer " + tokenLogistique))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode entree = trouverParId(objectMapper.readTree(reponse), tournee.getId());
        assertNotNull(entree, "la tournée créée doit apparaître dans la réponse");
        assertEquals(chef.getPrenom() + " " + chef.getNom(), entree.get("chefEquipeNom").asText());

        JsonNode recolteJson = entree.get("recoltes").get(0);
        assertEquals(verger.getNom(), recolteJson.get("vergerNom").asText());
        assertEquals(agriculteur.getPrenom() + " " + agriculteur.getNom(), recolteJson.get("agriculteurNom").asText());
        assertEquals(recolte.getQuantiteEstimee(), recolteJson.get("quantiteEstimee").asDouble());
    }

    private JsonNode trouverParId(JsonNode tableau, String id) {
        for (JsonNode element : tableau) {
            if (id.equals(element.get("id").asText())) {
                return element;
            }
        }
        return null;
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
        recolte.setQuantiteEstimee(123.0);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private Tournee creerTournee(String chefEquipeId, String recolteId) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setResponsableCollecteId("responsable-1");
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setStatut(StatutTournee.PLANIFIEE);
        tournee.setRecolteIds(List.of(recolteId));
        return tourneeRepository.save(tournee);
    }
}
