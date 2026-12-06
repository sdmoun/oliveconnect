package com.oliveconnect.donneeexterne;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.donneeexterne.dto.ResultatImport;
import com.oliveconnect.donneeexterne.repository.DonneeMeteoRepository;
import com.oliveconnect.donneeexterne.service.DonneeExterneImportService;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.variete.repository.VarieteOliveRepository;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Référentiels (variétés, pressoirs, ressources) et données dynamiques
 * (capacité des pressoirs) — III.2. Un seul répertoire de fichiers pour toute
 * la classe (@TempDir static, @DynamicPropertySource) : chaque test écrit son
 * propre fichier juste avant d'appeler la méthode d'import correspondante.
 */
@SpringBootTest
@ActiveProfiles("test")
class DonneeExterneImportServiceTest {

    @TempDir
    static Path dataDir;

    @DynamicPropertySource
    static void proprieteDataDir(DynamicPropertyRegistry registry) {
        registry.add("oliveconnect.import.data-dir", () -> dataDir.toString());
    }

    @Autowired
    private DonneeExterneImportService importService;
    @Autowired
    private VarieteOliveRepository varieteOliveRepository;
    @Autowired
    private PressoirRepository pressoirRepository;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private DonneeMeteoRepository donneeMeteoRepository;
    @Autowired
    private VergerRepository vergerRepository;
    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Test
    void importVarietes_fichierValide_toutesCreees() throws IOException {
        String suffixe = UUID.randomUUID().toString();
        ecrireFichier("varietes.json", """
                [
                  { "nom": "Chemlali-%s", "typeHuile": "Extra vierge", "periodeMaturiteTypique": "Octobre-Décembre" },
                  { "nom": "Chetoui-%s", "typeHuile": "Vierge", "periodeMaturiteTypique": "Septembre-Novembre" }
                ]
                """.formatted(suffixe, suffixe));

        ResultatImport resultat = importService.importerVarietes();

        assertEquals(2, resultat.crees());
        assertEquals(0, resultat.misAJour());
        assertTrue(resultat.rejets().isEmpty());
        assertTrue(varieteOliveRepository.findByNom("Chemlali-" + suffixe).isPresent());
        assertTrue(varieteOliveRepository.findByNom("Chetoui-" + suffixe).isPresent());
    }

    @Test
    void importVarietes_unElementInvalide_rejeteSansBloquerLesAutres() throws IOException {
        String suffixe = UUID.randomUUID().toString();
        ecrireFichier("varietes.json", """
                [
                  { "nom": "Oueslati-%s", "typeHuile": "Extra vierge", "periodeMaturiteTypique": "Novembre-Janvier" },
                  { "nom": "", "typeHuile": "Vierge", "periodeMaturiteTypique": "Septembre" },
                  { "nom": "Chemlali-%s", "typeHuile": "Extra vierge", "periodeMaturiteTypique": "Octobre" }
                ]
                """.formatted(suffixe, suffixe));

        ResultatImport resultat = importService.importerVarietes();

        assertEquals(2, resultat.crees(), "les deux variétés valides doivent être importées malgré l'élément invalide");
        assertEquals(1, resultat.rejets().size());
        assertTrue(resultat.rejets().get(0).contains("obligatoire"), "la raison du rejet doit être explicite");
    }

    @Test
    void importRessources_rejoue_metAJourSansDoublon() throws IOException {
        String libelle = "Benne-test-" + UUID.randomUUID();
        String fichier = """
                [ { "libelle": "%s", "type": "BENNE", "attributsSpecifiques": { "capaciteKg": 600 } } ]
                """.formatted(libelle);
        ecrireFichier("ressources.json", fichier);

        ResultatImport premier = importService.importerRessources();
        assertEquals(1, premier.crees());
        assertEquals(0, premier.misAJour());

        ResultatImport second = importService.importerRessources();
        assertEquals(0, second.crees(), "un second import ne doit pas recréer la ressource");
        assertEquals(1, second.misAJour());

        long correspondances = ressourceRepository.findByLibelle(libelle).isPresent() ? 1 : 0;
        assertEquals(1, correspondances, "aucun doublon : une seule ressource pour ce libellé");
    }

    @Test
    void importCapacitePressoirs_metAJourCapaciteJournaliereDuPressoirExistant() throws IOException {
        String nomPressoir = "Pressoir-test-" + UUID.randomUUID();
        ecrireFichier("pressoirs.json", """
                [ { "nom": "%s", "longitude": 10.76, "latitude": 34.74, "capaciteJournaliere": 1000 } ]
                """.formatted(nomPressoir));
        ResultatImport creation = importService.importerPressoirs();
        assertEquals(1, creation.crees());
        assertEquals(1000.0, pressoirRepository.findByNom(nomPressoir).orElseThrow().getCapaciteJournaliere());

        ecrireFichier("capacite-pressoirs.json", """
                [ { "nom": "%s", "capaciteJournaliere": 750 } ]
                """.formatted(nomPressoir));
        ResultatImport majCapacite = importService.importerCapacitePressoirs();

        assertEquals(1, majCapacite.misAJour());
        assertTrue(majCapacite.rejets().isEmpty());
        Pressoir apres = pressoirRepository.findByNom(nomPressoir).orElseThrow();
        assertEquals(750.0, apres.getCapaciteJournaliere(), "la donnée dynamique fixe la capacité du jour (ex. maintenance)");

        // Réimporter le référentiel ne doit pas écraser la capacité courante.
        ecrireFichier("pressoirs.json", """
                [ { "nom": "%s", "longitude": 10.76, "latitude": 34.74, "capaciteJournaliere": 1000 } ]
                """.formatted(nomPressoir));
        importService.importerPressoirs();
        assertEquals(750.0, pressoirRepository.findByNom(nomPressoir).orElseThrow().getCapaciteJournaliere());
    }

    @Test
    void importMeteo_rejoue_ignoreLeDoublonAuSecondImport() throws IOException {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(StatutVerger.EN_COURS_RECOLTE, agriculteur);
        ecrireFichier("meteo.json", """
                [ { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-04T06:00:00Z",
                    "temperature": 18.5, "pluviometrieMm": 0.0, "humidite": 55 } ]
                """.formatted(verger.getNom(), agriculteur.getEmail()));

        ResultatImport premier = importService.importerMeteo();
        assertEquals(1, premier.crees());
        assertEquals(0, premier.ignores());

        ResultatImport second = importService.importerMeteo();
        assertEquals(0, second.crees(), "le même relevé (vergerId + date) ne doit pas être réinséré");
        assertEquals(1, second.ignores());

        assertEquals(1, donneeMeteoRepository.findByVergerIdOrderByDateDesc(verger.getId()).size(),
                "un seul relevé en base malgré les deux imports");
    }

    @Test
    void importMeteo_referenceParNomDeVerger_resoluEnVergerId() throws IOException {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(StatutVerger.EN_COURS_RECOLTE, agriculteur);
        ecrireFichier("meteo.json", """
                [ { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-05T06:00:00Z",
                    "temperature": 19.0, "pluviometrieMm": 3.2, "humidite": 70 } ]
                """.formatted(verger.getNom(), agriculteur.getEmail()));

        ResultatImport resultat = importService.importerMeteo();

        assertEquals(1, resultat.crees());
        assertTrue(resultat.rejets().isEmpty());
        assertEquals(1, donneeMeteoRepository.findByVergerIdOrderByDateDesc(verger.getId()).size(),
                "le relevé doit être rattaché au vergerId résolu depuis le nom");
    }

    @Test
    void importMeteo_vergerInconnu_rejeteEtJournalise() throws IOException {
        Utilisateur agriculteur = creerAgriculteur();
        String nomInconnu = "verger-inconnu-" + UUID.randomUUID();
        ecrireFichier("meteo.json", """
                [ { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-05T06:00:00Z",
                    "temperature": 19.0, "pluviometrieMm": 0.0, "humidite": 60 } ]
                """.formatted(nomInconnu, agriculteur.getEmail()));

        ResultatImport resultat = importService.importerMeteo();

        assertEquals(0, resultat.crees());
        assertEquals(1, resultat.rejets().size());
        assertTrue(resultat.rejets().get(0).contains("verger inconnu"), "la raison du rejet doit être explicite");
    }

    @Test
    void importMeteo_nomDeVergerDuplique_rejeteEtJournalise() throws IOException {
        Utilisateur agriculteur = creerAgriculteur();
        String nomPartage = "Oliveraie Nord " + UUID.randomUUID();
        creerVerger(nomPartage, StatutVerger.EN_COURS_RECOLTE, agriculteur);
        creerVerger(nomPartage, StatutVerger.EN_COURS_RECOLTE, agriculteur);
        ecrireFichier("meteo.json", """
                [ { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-05T06:00:00Z",
                    "temperature": 19.0, "pluviometrieMm": 0.0, "humidite": 60 } ]
                """.formatted(nomPartage, agriculteur.getEmail()));

        ResultatImport resultat = importService.importerMeteo();

        assertEquals(0, resultat.crees());
        assertEquals(1, resultat.rejets().size());
        assertTrue(resultat.rejets().get(0).contains("plusieurs vergers"), "la raison du rejet doit être explicite");
    }

    /**
     * Le nom d'un verger n'est pas unique entre agriculteurs : deux agriculteurs
     * peuvent chacun avoir un verger « Oliveraie Nord ». La clé naturelle de
     * résolution est (vergerNom, agriculteurEmail), donc chaque relevé doit
     * rejoindre le verger de son propre agriculteur, jamais celui de l'autre.
     */
    @Test
    void importMeteo_memeNomDeVergerChezDeuxAgriculteurs_chaqueReleveVaAuBonVerger() throws IOException {
        String nomPartage = "Oliveraie Nord " + UUID.randomUUID();
        Utilisateur agriculteurA = creerAgriculteur();
        Utilisateur agriculteurB = creerAgriculteur();
        Verger vergerA = creerVerger(nomPartage, StatutVerger.EN_COURS_RECOLTE, agriculteurA);
        Verger vergerB = creerVerger(nomPartage, StatutVerger.EN_COURS_RECOLTE, agriculteurB);
        ecrireFichier("meteo.json", """
                [ { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-05T06:00:00Z",
                    "temperature": 19.0, "pluviometrieMm": 3.2, "humidite": 70 },
                  { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-05T06:00:00Z",
                    "temperature": 21.0, "pluviometrieMm": 1.1, "humidite": 65 } ]
                """.formatted(nomPartage, agriculteurA.getEmail(), nomPartage, agriculteurB.getEmail()));

        ResultatImport resultat = importService.importerMeteo();

        assertEquals(2, resultat.crees());
        assertTrue(resultat.rejets().isEmpty());
        assertEquals(1, donneeMeteoRepository.findByVergerIdOrderByDateDesc(vergerA.getId()).size(),
                "le relevé de l'agriculteur A doit rejoindre le verger de l'agriculteur A");
        assertEquals(1, donneeMeteoRepository.findByVergerIdOrderByDateDesc(vergerB.getId()).size(),
                "le relevé de l'agriculteur B doit rejoindre le verger de l'agriculteur B");
        assertEquals(19.0, donneeMeteoRepository.findByVergerIdOrderByDateDesc(vergerA.getId()).get(0).getTemperature(), 0.0001);
        assertEquals(21.0, donneeMeteoRepository.findByVergerIdOrderByDateDesc(vergerB.getId()).get(0).getTemperature(), 0.0001);
    }

    @Test
    void importCapteursMaturite_metAJourLaMaturiteDuVergerAvecLaMesurePlusRecente() throws IOException {
        Utilisateur agriculteur = creerAgriculteur();
        Verger verger = creerVerger(StatutVerger.EN_ATTENTE, agriculteur);
        ecrireFichier("capteurs-maturite.json", """
                [ { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-05T06:00:00Z",
                    "niveauMaturiteMesure": 0.5, "capteurId": "CAPT-TEST" },
                  { "vergerNom": "%s", "agriculteurEmail": "%s", "date": "2026-12-05T18:00:00Z",
                    "niveauMaturiteMesure": 0.85, "capteurId": "CAPT-TEST" } ]
                """.formatted(verger.getNom(), agriculteur.getEmail(), verger.getNom(), agriculteur.getEmail()));

        ResultatImport resultat = importService.importerCapteursMaturite();

        assertEquals(2, resultat.crees());
        Verger apres = vergerRepository.findById(verger.getId()).orElseThrow();
        assertEquals(0.85, apres.getNiveauMaturite(), 0.0001,
                "le verger doit refléter la mesure la plus récente, pas la première importée");
        assertEquals(StatutVerger.MATURITE_OPTIMALE, apres.getStatut(),
                "seuil de 0.8 dépassé et verger EN_ATTENTE : passage en MATURITE_OPTIMALE");
        assertEquals(Instant.parse("2026-12-05T18:00:00Z"), apres.getDateDerniereMesureMaturite(),
                "la date de dernière mesure doit refléter la mesure la plus récente, pas forcément la dernière traitée");
    }

    private Utilisateur creerAgriculteur() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom("Nom");
        utilisateur.setPrenom("Prenom");
        utilisateur.setEmail("agriculteur-" + UUID.randomUUID() + "@oliveconnect.tn");
        utilisateur.setRole(RoleUtilisateur.AGRICULTEUR);
        return utilisateurRepository.save(utilisateur);
    }

    private Verger creerVerger(StatutVerger statut, Utilisateur agriculteur) {
        return creerVerger("verger-test-" + UUID.randomUUID(), statut, agriculteur);
    }

    private Verger creerVerger(String nom, StatutVerger statut, Utilisateur agriculteur) {
        Verger verger = new Verger();
        verger.setNom(nom);
        verger.setAgriculteurId(agriculteur.getId());
        verger.setLocalisation(new GeoJsonPoint(10.76, 34.74));
        verger.setSuperficie(5.0);
        verger.setStatut(statut);
        verger.setDateCreation(Instant.now());
        return vergerRepository.save(verger);
    }

    private void ecrireFichier(String nom, String contenu) throws IOException {
        Files.writeString(dataDir.resolve(nom), contenu);
    }
}
