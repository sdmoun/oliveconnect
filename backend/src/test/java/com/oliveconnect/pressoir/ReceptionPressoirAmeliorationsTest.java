package com.oliveconnect.pressoir;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.QualiteOlive;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.pressoir.service.PressoirService;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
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
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Réceptions au pressoir : une benne n'est pesée qu'une fois par tournée, la capacité
 * journalière est réservée par un update conditionnel atomique (chargesPressoir), et la liste des tournées recevables
 * fournit les bennes de chaque tournée et le poids attendu.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReceptionPressoirAmeliorationsTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UtilisateurRepository utilisateurRepository;
    @Autowired
    private PressoirRepository pressoirRepository;
    @Autowired
    private PressoirService pressoirService;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private RecolteRepository recolteRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void memeBenneDeuxFois_secondeRefusee_capaciteDecrementeeUneSeuleFois() throws Exception {
        Pressoir pressoir = creerPressoir(1000);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        Ressource benne = creerBenne("Benne A");
        Tournee tournee = creerTournee(List.of(benne.getId()), List.of());
        String corps = objectMapper.writeValueAsString(
                new CreateReceptionRequest(tournee.getId(), benne.getId(), 300.0, QualiteOlive.EXTRA));

        mockMvc.perform(post("/api/pressoirs/{id}/receptions", pressoir.getId())
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/pressoirs/{id}/receptions", pressoir.getId())
                        .header("Authorization", "Bearer " + token(responsable))
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isConflict());

        assertEquals(300.0, pressoirService.poidsRecu(pressoir.getId(), FuseauMetier.jour(Instant.now())),
                "la charge du jour ne compte la benne qu'une fois");
    }

    @Test
    void capaciteJournaliere_reserveConditionnelle_etRemiseAZeroLeLendemain() {
        Pressoir pressoir = creerPressoir(100);
        LocalDate jour = LocalDate.of(2026, 12, 6);

        pressoirService.reserverCapacite(pressoir.getId(), jour, 60);
        assertThrows(BusinessRuleException.class, () -> pressoirService.reserverCapacite(pressoir.getId(), jour, 50),
                "60 + 50 dépasserait les 100 kg/jour");
        assertEquals(60.0, pressoirService.poidsRecu(pressoir.getId(), jour), "un refus ne modifie pas le compteur");
        pressoirService.reserverCapacite(pressoir.getId(), jour, 40);
        assertEquals(100.0, pressoirService.poidsRecu(pressoir.getId(), jour));

        pressoirService.reserverCapacite(pressoir.getId(), jour.plusDays(1), 100);
        assertEquals(100.0, pressoirService.poidsRecu(pressoir.getId(), jour.plusDays(1)),
                "nouveau jour : toute la capacité est de nouveau disponible");
    }

    @Test
    void reservationsSimultanees_neDepassentJamaisLaCapaciteDuJour() throws Exception {
        Pressoir pressoir = creerPressoir(1000);
        LocalDate jour = LocalDate.of(2026, 12, 7);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Boolean>> essais = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            essais.add(pool.submit(() -> {
                try {
                    pressoirService.reserverCapacite(pressoir.getId(), jour, 100);
                    return true;
                } catch (BusinessRuleException refus) {
                    return false;
                }
            }));
        }
        long acceptees = 0;
        for (Future<Boolean> essai : essais) {
            if (essai.get()) {
                acceptees++;
            }
        }
        pool.shutdown();

        assertEquals(10, acceptees, "1000 kg/jour : exactement 10 bennes de 100 kg acceptées sur 20");
        assertEquals(1000.0, pressoirService.poidsRecu(pressoir.getId(), jour));
    }

    @Test
    void listeDesPressoirs_chargeDuJourDemande() throws Exception {
        Pressoir pressoir = creerPressoir(500);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        pressoirService.reserverCapacite(pressoir.getId(), LocalDate.of(2026, 12, 8), 120);

        String reponse = mockMvc.perform(get("/api/pressoirs").param("jour", "2026-12-08")
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        JsonNode vue = StreamSupport.stream(objectMapper.readTree(reponse).spliterator(), false)
                .filter(p -> p.get("id").asText().equals(pressoir.getId()))
                .findFirst().orElseThrow();
        assertEquals(500.0, vue.get("capaciteJournaliere").asDouble());
        assertEquals(120.0, vue.get("poidsRecuDuJour").asDouble());
        assertEquals(380.0, vue.get("capaciteRestanteDuJour").asDouble());
    }

    @Test
    void recevables_bennesDeLaTourneeEtPoidsAttendu() throws Exception {
        Pressoir pressoir = creerPressoir(1000);
        Utilisateur responsable = creerResponsablePressoir(pressoir.getId());
        Ressource benne = creerBenne("Benne rouge");
        Recolte estimee = creerRecolte(200, null);
        Recolte pesee = creerRecolte(500, 450.0);
        Tournee tournee = creerTournee(List.of(benne.getId()), List.of(estimee.getId(), pesee.getId()));

        String reponse = mockMvc.perform(get("/api/tournees/recevables")
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        JsonNode vue = StreamSupport.stream(objectMapper.readTree(reponse).spliterator(), false)
                .filter(t -> t.get("id").asText().equals(tournee.getId()))
                .findFirst().orElseThrow();
        assertEquals(650.0, vue.get("poidsAttendu").asDouble(), "quantité récoltée si saisie, sinon estimée");
        assertEquals(1, vue.get("bennes").size());
        assertEquals(benne.getId(), vue.get("bennes").get(0).get("id").asText());
        assertEquals("Benne rouge", vue.get("bennes").get(0).get("libelle").asText());
    }

    private Tournee creerTournee(List<String> benneIds, List<String> recolteIds) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(Instant.now());
        tournee.setStatut(StatutTournee.EN_COURS);
        tournee.setRecolteIds(recolteIds);
        tournee.setRessourcesAffectees(benneIds.stream()
                .map(id -> new AffectationRessource(id, TypeRessource.BENNE, Instant.now(), Instant.now()))
                .toList());
        return tourneeRepository.save(tournee);
    }

    private Ressource creerBenne(String libelle) {
        Ressource benne = new Ressource();
        benne.setType(TypeRessource.BENNE);
        benne.setLibelle(libelle);
        benne.setStatut(StatutRessource.DISPONIBLE);
        return ressourceRepository.save(benne);
    }

    private Recolte creerRecolte(double estimee, Double recoltee) {
        Recolte recolte = new Recolte();
        recolte.setVergerId("verger-" + UUID.randomUUID());
        recolte.setAgriculteurId("agri-" + UUID.randomUUID());
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(StatutRecolte.EN_COURS);
        recolte.setDateSouhaitee(Instant.now());
        recolte.setQuantiteEstimee(estimee);
        recolte.setQuantiteRecoltee(recoltee);
        recolte.setDateCreation(Instant.now());
        recolte.setDateModification(Instant.now());
        return recolteRepository.save(recolte);
    }

    private Pressoir creerPressoir(double capacite) {
        Pressoir pressoir = new Pressoir();
        pressoir.setNom("Pressoir " + UUID.randomUUID().toString().substring(0, 4));
        pressoir.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        pressoir.setCapaciteJournaliere(capacite);
        return pressoirRepository.save(pressoir);
    }

    private Utilisateur creerResponsablePressoir(String pressoirId) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("pressoir-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(RoleUtilisateur.RESPONSABLE_PRESSOIR);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        ProfilUtilisateur profil = new ProfilUtilisateur();
        profil.setPressoirId(pressoirId);
        utilisateur.setProfil(profil);
        return utilisateurRepository.save(utilisateur);
    }

    private String token(Utilisateur utilisateur) {
        return jwtService.generateToken(new CustomUserDetails(utilisateur));
    }
}
