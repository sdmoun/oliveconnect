package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Règles de planification d'une tournée : statut des récoltes, présence d'une
 * BENNE, date non passée. `TourneeService.planifier` est @Transactional (voir
 * TourneePlanifierTransactionTest) : toute invocation qui dépasse la première
 * vérification (donc qui touche réellement Mongo) exige un replica set, que
 * l'embedded Mongo standalone des autres tests refuse — d'où la même
 * configuration Testcontainers ici, avec MockMvc en plus pour vérifier les
 * codes HTTP (409/400) réellement renvoyés par le contrôleur.
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=de.flapdoodle.embed.mongo.spring.autoconfigure.EmbeddedMongoAutoConfiguration",
        "oliveconnect.import.data-dir=./build/non-existent-test-import-dir"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PlanifierTourneeReglesTest {

    @Container
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:7.0.5");

    @DynamicPropertySource
    static void proprietesMongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri",
                () -> mongoDBContainer.getReplicaSetUrl("oliveconnect-planifier-regles-test"));
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    /** Règle 1 (première moitié) : une récolte non VALIDEE ne peut pas être planifiée. */
    @Test
    void planifier_recolteNonValidee_409() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId(), StatutRecolte.DEMANDEE);
        Ressource benne = creerRessource(TypeRessource.BENNE);
        Instant dateTournee = Instant.now();

        String corps = corpsPlanification(dateTournee, List.of(recolte.getId()), List.of(benne.getId()));

        mockMvc.perform(post("/api/tournees")
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isConflict());
    }

    /** Règle 1 (seconde moitié) : annuler une tournée PLANIFIEE remet ses récoltes en VALIDEE. */
    @Test
    void annuler_tourneePlanifiee_remetRecoltesEnValidee() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId(), StatutRecolte.PLANIFIEE);

        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setResponsableCollecteId(responsable.getId());
        tournee.setChefEquipeId("chef-equipe-1");
        tournee.setStatut(StatutTournee.PLANIFIEE);
        tournee.setRecolteIds(List.of(recolte.getId()));
        tournee = tourneeRepository.save(tournee);

        recolte.setTourneeId(tournee.getId());
        recolteRepository.save(recolte);

        mockMvc.perform(patch("/api/tournees/{id}/annuler", tournee.getId())
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk());

        Recolte recolteApres = recolteRepository.findById(recolte.getId()).orElseThrow();
        assertEquals(StatutRecolte.VALIDEE, recolteApres.getStatut());
        assertNull(recolteApres.getTourneeId());
    }

    /** Règle 2 : une tournée doit comporter au moins une ressource de type BENNE. */
    @Test
    void planifier_sansBenne_400() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId(), StatutRecolte.VALIDEE);
        Ressource tracteur = creerRessource(TypeRessource.TRACTEUR);
        Instant dateTournee = Instant.now();

        String corps = corpsPlanification(dateTournee, List.of(recolte.getId()), List.of(tracteur.getId()));

        mockMvc.perform(post("/api/tournees")
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isBadRequest());
    }

    /** Règle 3 : la date de la tournée ne peut pas être antérieure à aujourd'hui (fuseau Africa/Tunis). */
    @Test
    void planifier_dateAnterieureAujourdhui_400() throws Exception {
        Utilisateur responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        Utilisateur agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        Verger verger = creerVerger(agriculteur.getId());
        Recolte recolte = creerRecolte(agriculteur.getId(), verger.getId(), StatutRecolte.VALIDEE);
        Ressource benne = creerRessource(TypeRessource.BENNE);
        Instant hier = LocalDate.now(FuseauMetier.ZONE).minusDays(1).atStartOfDay(FuseauMetier.ZONE).toInstant();

        String corps = corpsPlanification(hier, List.of(recolte.getId()), List.of(benne.getId()));

        mockMvc.perform(post("/api/tournees")
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isBadRequest());
    }

    private String corpsPlanification(Instant dateTournee, List<String> recolteIds, List<String> ressourceIds) {
        List<String> affectations = ressourceIds.stream()
                .map(id -> String.format(
                        "{\"ressourceId\":\"%s\",\"creneauDebut\":\"%s\",\"creneauFin\":\"%s\"}",
                        id, dateTournee, dateTournee.plusSeconds(3600)))
                .toList();
        String recolteIdsJson = recolteIds.stream().map(id -> "\"" + id + "\"")
                .reduce((a, b) -> a + "," + b).orElse("");
        return String.format(
                "{\"dateTournee\":\"%s\",\"chefEquipeId\":\"chef-equipe-1\",\"recolteIds\":[%s],\"ressources\":[%s]}",
                dateTournee, recolteIdsJson, String.join(",", affectations));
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
        Parcelle parcelle = new Parcelle();
        parcelle.setId(UUID.randomUUID().toString());
        parcelle.setNom("Parcelle 1");
        parcelle.setSuperficie(1.0);
        parcelle.setNombreArbres(50);
        verger.setParcelles(List.of(parcelle));
        return vergerRepository.save(verger);
    }

    private Recolte creerRecolte(String agriculteurId, String vergerId, StatutRecolte statut) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(vergerId);
        recolte.setAgriculteurId(agriculteurId);
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(statut);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(100.0);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private Ressource creerRessource(TypeRessource type) {
        Ressource ressource = new Ressource();
        ressource.setType(type);
        ressource.setLibelle(type.name());
        ressource.setStatut(StatutRessource.DISPONIBLE);
        return ressourceRepository.save(ressource);
    }
}
