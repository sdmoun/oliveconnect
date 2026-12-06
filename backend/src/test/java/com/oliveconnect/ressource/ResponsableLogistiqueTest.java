package com.oliveconnect.ressource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.notification.repository.NotificationRepository;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Responsable logistique : ressources avec les attributs de leur sous-classe (Ouvrier,
 * Tracteur, Benne, Materiel), modification, et changement de statut qui prévient les
 * tournées à venir encore dépendantes de la ressource.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResponsableLogistiqueTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void creation_attributsSelonLeType() throws Exception {
        String jeton = "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_LOGISTIQUE));

        mockMvc.perform(post("/api/ressources").header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MATERIEL\",\"libelle\":\"Vibrateurs\",\"attributsSpecifiques\":{\"nature\":\" Vibrateur \",\"quantiteDisponible\":4}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attributsSpecifiques.nature").value("Vibrateur"))
                .andExpect(jsonPath("$.attributsSpecifiques.quantiteDisponible").value(4));

        // Benne sans capacité : refusée (le tableau de bord en a besoin).
        mockMvc.perform(post("/api/ressources").header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"BENNE\",\"libelle\":\"Benne X\"}"))
                .andExpect(status().isBadRequest());
        // Attribut d'un autre type : refusé.
        mockMvc.perform(post("/api/ressources").header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"OUVRIER\",\"libelle\":\"Équipe D\",\"attributsSpecifiques\":{\"capaciteKg\":500}}"))
                .andExpect(status().isBadRequest());
        // Matériel sans quantité entière : refusé.
        mockMvc.perform(post("/api/ressources").header("Authorization", jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MATERIEL\",\"libelle\":\"Filets\",\"attributsSpecifiques\":{\"nature\":\"Filet\",\"quantiteDisponible\":2.5}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void modification_libelleEtAttributs_reserveeALaLogistique() throws Exception {
        Ressource tracteur = creerRessource(TypeRessource.TRACTEUR);
        String corps = "{\"libelle\":\"Tracteur Massey 7\",\"attributsSpecifiques\":{\"immatriculation\":\"123 TU 4567\"}}";

        mockMvc.perform(put("/api/ressources/{id}", tracteur.getId())
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE)))
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/ressources/{id}", tracteur.getId())
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_LOGISTIQUE)))
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.libelle").value("Tracteur Massey 7"))
                .andExpect(jsonPath("$.type").value("TRACTEUR"))
                .andExpect(jsonPath("$.attributsSpecifiques.immatriculation").value("123 TU 4567"));
    }

    @Test
    void maintenance_signaleLesTourneesAVenir_etPrevientResponsableEtChef() throws Exception {
        Utilisateur logistique = creerUtilisateur(RoleUtilisateur.RESPONSABLE_LOGISTIQUE);
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        Ressource tracteur = creerRessource(TypeRessource.TRACTEUR);
        Tournee aVenir = creerTournee(responsable.getId(), chef.getId(), tracteur.getId(),
                Instant.now().plus(3, ChronoUnit.DAYS), StatutTournee.PLANIFIEE);
        creerTournee(responsable.getId(), chef.getId(), tracteur.getId(),
                Instant.now().minus(5, ChronoUnit.DAYS), StatutTournee.TERMINEE);

        String reponse = mockMvc.perform(patch("/api/ressources/{id}/statut", tracteur.getId())
                        .param("statut", "MAINTENANCE").header("Authorization", "Bearer " + token(logistique)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ressource.statut").value("MAINTENANCE"))
                .andReturn().getResponse().getContentAsString();

        JsonNode impactees = objectMapper.readTree(reponse).get("tourneesImpactees");
        assertEquals(1, impactees.size(), "seule la tournée à venir compte, pas la tournée passée");
        assertEquals(aVenir.getId(), impactees.get(0).get("id").asText());
        for (Utilisateur destinataire : List.of(responsable, chef)) {
            assertTrue(notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(destinataire.getId()).stream()
                    .anyMatch(n -> n.getTypeEvenement().equals("RESSOURCE_INDISPONIBLE")
                            && n.getMessage().contains(tracteur.getLibelle())));
        }

        // Retour en service : plus rien d'impacté.
        mockMvc.perform(patch("/api/ressources/{id}/statut", tracteur.getId())
                        .param("statut", "DISPONIBLE").header("Authorization", "Bearer " + token(logistique)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tourneesImpactees.length()").value(0));
    }

    @Test
    void statut_responsableCollecte_403() throws Exception {
        Ressource benne = creerRessource(TypeRessource.BENNE);
        mockMvc.perform(patch("/api/ressources/{id}/statut", benne.getId()).param("statut", "MAINTENANCE")
                        .header("Authorization", "Bearer " + token(creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE))))
                .andExpect(status().isForbidden());
        assertEquals(StatutRessource.DISPONIBLE, ressourceRepository.findById(benne.getId()).orElseThrow().getStatut());
    }

    private Tournee creerTournee(String responsableId, String chefId, String ressourceId, Instant date, StatutTournee statut) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(date);
        tournee.setResponsableCollecteId(responsableId);
        tournee.setChefEquipeId(chefId);
        tournee.setStatut(statut);
        tournee.setRecolteIds(new ArrayList<>());
        tournee.setRessourcesAffectees(new ArrayList<>(List.of(
                new AffectationRessource(ressourceId, TypeRessource.TRACTEUR, date, date.plusSeconds(3600)))));
        return tourneeRepository.save(tournee);
    }

    private Ressource creerRessource(TypeRessource type) {
        Ressource ressource = new Ressource();
        ressource.setType(type);
        ressource.setLibelle(type + "-" + UUID.randomUUID());
        ressource.setStatut(StatutRessource.DISPONIBLE);
        return ressourceRepository.save(ressource);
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
