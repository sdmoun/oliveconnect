package com.oliveconnect.donneeexterne;

import com.oliveconnect.donneeexterne.dto.ResultatImport;
import com.oliveconnect.donneeexterne.repository.DonneeMeteoRepository;
import com.oliveconnect.donneeexterne.service.DonneeExterneImportService;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.variete.repository.VarieteOliveRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
    void importCapacitePressoirs_metAJourCapaciteDisponibleDuPressoirExistant() throws IOException {
        String nomPressoir = "Pressoir-test-" + UUID.randomUUID();
        ecrireFichier("pressoirs.json", """
                [ { "nom": "%s", "longitude": 10.76, "latitude": 34.74, "capaciteTotale": 1000 } ]
                """.formatted(nomPressoir));
        ResultatImport creation = importService.importerPressoirs();
        assertEquals(1, creation.crees());
        assertEquals(1000.0, pressoirRepository.findByNom(nomPressoir).orElseThrow().getCapaciteDisponible());

        ecrireFichier("capacite-pressoirs.json", """
                [ { "nom": "%s", "capaciteDisponible": 750 } ]
                """.formatted(nomPressoir));
        ResultatImport majCapacite = importService.importerCapacitePressoirs();

        assertEquals(1, majCapacite.misAJour());
        assertTrue(majCapacite.rejets().isEmpty());
        Pressoir apres = pressoirRepository.findByNom(nomPressoir).orElseThrow();
        assertEquals(750.0, apres.getCapaciteDisponible());
        assertEquals(1000.0, apres.getCapaciteTotale(), "la capacité totale (référentiel) n'est pas affectée par la donnée dynamique");
    }

    @Test
    void importMeteo_rejoue_ignoreLeDoublonAuSecondImport() throws IOException {
        String vergerId = "verger-test-" + UUID.randomUUID();
        ecrireFichier("meteo.json", """
                [ { "vergerId": "%s", "date": "2026-12-04T06:00:00Z", "temperature": 18.5,
                    "pluviometrieMm": 0.0, "humidite": 55 } ]
                """.formatted(vergerId));

        ResultatImport premier = importService.importerMeteo();
        assertEquals(1, premier.crees());
        assertEquals(0, premier.ignores());

        ResultatImport second = importService.importerMeteo();
        assertEquals(0, second.crees(), "le même relevé (vergerId + date) ne doit pas être réinséré");
        assertEquals(1, second.ignores());

        assertEquals(1, donneeMeteoRepository.findByVergerIdOrderByDateDesc(vergerId).size(),
                "un seul relevé en base malgré les deux imports");
    }

    private void ecrireFichier(String nom, String contenu) throws IOException {
        Files.writeString(dataDir.resolve(nom), contenu);
    }
}
