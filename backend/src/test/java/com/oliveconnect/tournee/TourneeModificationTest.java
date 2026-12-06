package com.oliveconnect.tournee;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeRecolte;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.repository.RecolteRepository;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.tournee.dto.AffectationRequest;
import com.oliveconnect.tournee.dto.ModifierTourneeRequest;
import com.oliveconnect.tournee.entity.AffectationRessource;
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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Modification d'une tournée PLANIFIEE (PUT /api/tournees/{id}) et disponibilité des
 * ressources à une date (GET /api/ressources/disponibilite).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TourneeModificationTest {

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
    private RessourceRepository ressourceRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    private Utilisateur responsable;
    private Utilisateur chef;
    private Utilisateur agriculteur;
    private Verger verger;
    private Recolte dansLaTournee;
    private Recolte validee;
    private Ressource benne;
    private Ressource tracteurLibre;
    private Ressource tracteurPris;
    private Ressource ouvrierEnMaintenance;
    private Tournee tournee;
    private Tournee autreTournee;
    private Instant dateTournee;

    @BeforeEach
    void setUp() {
        responsable = creerUtilisateur(RoleUtilisateur.RESPONSABLE_COLLECTE);
        chef = creerUtilisateur(RoleUtilisateur.CHEF_EQUIPE);
        agriculteur = creerUtilisateur(RoleUtilisateur.AGRICULTEUR);
        verger = creerVerger();

        // Jour unique par test (dans plusieurs années) : les autres tests ne l'occupent pas.
        dateTournee = Instant.now().plus(1000 + (long) (Math.random() * 50_000), ChronoUnit.DAYS)
                .truncatedTo(ChronoUnit.DAYS).plus(8, ChronoUnit.HOURS);

        benne = creerRessource(TypeRessource.BENNE, StatutRessource.DISPONIBLE);
        tracteurLibre = creerRessource(TypeRessource.TRACTEUR, StatutRessource.DISPONIBLE);
        tracteurPris = creerRessource(TypeRessource.TRACTEUR, StatutRessource.DISPONIBLE);
        ouvrierEnMaintenance = creerRessource(TypeRessource.OUVRIER, StatutRessource.MAINTENANCE);

        dansLaTournee = creerRecolte(StatutRecolte.PLANIFIEE);
        validee = creerRecolte(StatutRecolte.VALIDEE);

        tournee = creerTournee(List.of(dansLaTournee.getId()), List.of(benne));
        dansLaTournee.setTourneeId(tournee.getId());
        recolteRepository.save(dansLaTournee);

        // Le même jour, une autre tournée occupe tracteurPris.
        autreTournee = creerTournee(List.of(), List.of(tracteurPris));
    }

    @Test
    void ajouterRecolteEtRessource_retirerRecolte_etNotifier() throws Exception {
        modifier(List.of(validee.getId()), List.of(benne, tracteurLibre)).andExpect(status().isOk());

        Tournee apres = tourneeRepository.findById(tournee.getId()).orElseThrow();
        assertEquals(List.of(validee.getId()), apres.getRecolteIds());
        assertEquals(List.of(benne.getId(), tracteurLibre.getId()),
                apres.getRessourcesAffectees().stream().map(AffectationRessource::getRessourceId).toList());

        Recolte ajoutee = recolteRepository.findById(validee.getId()).orElseThrow();
        assertEquals(StatutRecolte.PLANIFIEE, ajoutee.getStatut());
        assertEquals(tournee.getId(), ajoutee.getTourneeId());

        Recolte retiree = recolteRepository.findById(dansLaTournee.getId()).orElseThrow();
        assertEquals(StatutRecolte.VALIDEE, retiree.getStatut(), "une récolte retirée reste validée");
        assertNull(retiree.getTourneeId());

        List<String> types = notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(agriculteur.getId())
                .stream().map(Notification::getTypeEvenement).toList();
        assertTrue(types.contains("RECOLTE_PLANIFIEE"));
        assertTrue(types.contains("RECOLTE_RETIREE"));
    }

    @Test
    void ressourceDejaPriseCeJourLa_refusee_sansRienModifier() throws Exception {
        modifier(List.of(dansLaTournee.getId(), validee.getId()), List.of(benne, tracteurPris))
                .andExpect(status().isConflict());

        Tournee apres = tourneeRepository.findById(tournee.getId()).orElseThrow();
        assertEquals(List.of(dansLaTournee.getId()), apres.getRecolteIds(), "aucune écriture avant les vérifications");
        assertEquals(StatutRecolte.VALIDEE, recolteRepository.findById(validee.getId()).orElseThrow().getStatut());
    }

    @Test
    void retirerLaSeuleBenne_refuse() throws Exception {
        modifier(List.of(dansLaTournee.getId()), List.of(tracteurLibre)).andExpect(status().isBadRequest());
    }

    @Test
    void ajouterUneRecolteNonValidee_refuse() throws Exception {
        Recolte demandee = creerRecolte(StatutRecolte.DEMANDEE);
        modifier(List.of(dansLaTournee.getId(), demandee.getId()), List.of(benne)).andExpect(status().isConflict());
    }

    @Test
    void tourneeEnCours_nonModifiable() throws Exception {
        tournee.setStatut(StatutTournee.EN_COURS);
        tourneeRepository.save(tournee);
        modifier(List.of(dansLaTournee.getId()), List.of(benne)).andExpect(status().isConflict());
    }

    @Test
    void chefEquipe_interdit() throws Exception {
        mockMvc.perform(put("/api/tournees/{id}", tournee.getId())
                        .header("Authorization", "Bearer " + token(chef))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requete(List.of(dansLaTournee.getId()), List.of(benne)))))
                .andExpect(status().isForbidden());
    }

    @Test
    void disponibilite_aLaDateDeLaTournee_avecMotifs() throws Exception {
        JsonNode lignes = disponibilite(null);

        assertTrue(ligne(lignes, tracteurLibre).get("disponible").asBoolean());
        assertFalse(ligne(lignes, tracteurPris).get("disponible").asBoolean());
        assertEquals(autreTournee.getId(), ligne(lignes, tracteurPris).get("tourneeId").asText());
        assertEquals("En maintenance", ligne(lignes, ouvrierEnMaintenance).get("motif").asText());
        assertFalse(ligne(lignes, benne).get("disponible").asBoolean(), "la benne est prise par la tournée");

        // En modifiant la tournée, ses propres ressources restent sélectionnables.
        JsonNode pourModification = disponibilite(tournee.getId());
        assertTrue(ligne(pourModification, benne).get("disponible").asBoolean());
        assertFalse(ligne(pourModification, tracteurPris).get("disponible").asBoolean());

        // Le lendemain, tout ce qui est en état de marche est libre.
        String lendemain = LocalDate.ofInstant(dateTournee, java.time.ZoneId.of("Africa/Tunis")).plusDays(1).toString();
        JsonNode autreJour = objectMapper.readTree(mockMvc.perform(get("/api/ressources/disponibilite")
                        .param("date", lendemain)
                        .header("Authorization", "Bearer " + token(responsable)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(ligne(autreJour, tracteurPris).get("disponible").asBoolean());
    }

    private JsonNode disponibilite(String tourneeExclue) throws Exception {
        var requete = get("/api/ressources/disponibilite")
                .param("date", LocalDate.ofInstant(dateTournee, java.time.ZoneId.of("Africa/Tunis")).toString())
                .header("Authorization", "Bearer " + token(responsable));
        if (tourneeExclue != null) {
            requete = requete.param("tourneeExclue", tourneeExclue);
        }
        return objectMapper.readTree(mockMvc.perform(requete).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private static JsonNode ligne(JsonNode lignes, Ressource ressource) {
        return StreamSupport.stream(lignes.spliterator(), false)
                .filter(l -> l.get("id").asText().equals(ressource.getId()))
                .findFirst().orElseThrow();
    }

    private ResultActions modifier(List<String> recolteIds, List<Ressource> ressources) throws Exception {
        return mockMvc.perform(put("/api/tournees/{id}", tournee.getId())
                .header("Authorization", "Bearer " + token(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(requete(recolteIds, ressources))));
    }

    private ModifierTourneeRequest requete(List<String> recolteIds, List<Ressource> ressources) {
        return new ModifierTourneeRequest(chef.getId(), recolteIds, ressources.stream()
                .map(r -> new AffectationRequest(r.getId(), dateTournee, dateTournee.plus(6, ChronoUnit.HOURS)))
                .toList());
    }

    private Tournee creerTournee(List<String> recolteIds, List<Ressource> ressources) {
        Tournee t = new Tournee();
        t.setDateTournee(dateTournee);
        t.setChefEquipeId(chef.getId());
        t.setResponsableCollecteId(responsable.getId());
        t.setStatut(StatutTournee.PLANIFIEE);
        t.setRecolteIds(new ArrayList<>(recolteIds));
        t.setRessourcesAffectees(new ArrayList<>(ressources.stream()
                .map(r -> new AffectationRessource(r.getId(), r.getType(), dateTournee, dateTournee.plus(6, ChronoUnit.HOURS)))
                .toList()));
        return tourneeRepository.save(t);
    }

    private Ressource creerRessource(TypeRessource type, StatutRessource statut) {
        Ressource r = new Ressource();
        r.setType(type);
        r.setLibelle(type + " " + UUID.randomUUID().toString().substring(0, 6));
        r.setStatut(statut);
        return ressourceRepository.save(r);
    }

    private Recolte creerRecolte(StatutRecolte statut) {
        Recolte recolte = new Recolte();
        recolte.setVergerId(verger.getId());
        recolte.setAgriculteurId(agriculteur.getId());
        recolte.setType(TypeRecolte.PLANIFIEE);
        recolte.setStatut(statut);
        recolte.setDateSouhaitee(dateTournee);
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
        utilisateur.setEmail("modif-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setMotDePasseHash(passwordEncoder.encode("Passw0rd!2026"));
        utilisateur.setRole(role);
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());
        utilisateur.setProfil(new ProfilUtilisateur());
        return utilisateurRepository.save(utilisateur);
    }

    private Verger creerVerger() {
        Verger v = new Verger();
        v.setNom("Verger modif " + UUID.randomUUID().toString().substring(0, 4));
        v.setAgriculteurId(agriculteur.getId());
        v.setLocalisation(new GeoJsonPoint(10.5, 34.7));
        v.setSuperficie(2.0);
        v.setStatut(StatutVerger.EN_ATTENTE);
        v.setDateCreation(Instant.now());
        return vergerRepository.save(v);
    }
}
