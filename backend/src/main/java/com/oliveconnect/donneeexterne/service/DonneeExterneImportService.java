package com.oliveconnect.donneeexterne.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.donneeexterne.dto.CapacitePressoirImportDto;
import com.oliveconnect.donneeexterne.dto.CapteurMaturiteImportDto;
import com.oliveconnect.donneeexterne.dto.JournalImport;
import com.oliveconnect.donneeexterne.dto.MeteoImportDto;
import com.oliveconnect.donneeexterne.dto.PressoirImportDto;
import com.oliveconnect.donneeexterne.dto.RessourceImportDto;
import com.oliveconnect.donneeexterne.dto.ResultatImport;
import com.oliveconnect.donneeexterne.dto.VarieteImportDto;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.repository.DonneeCapteurMaturiteRepository;
import com.oliveconnect.donneeexterne.repository.DonneeMeteoRepository;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.repository.PressoirRepository;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.variete.entity.VarieteOlive;
import com.oliveconnect.variete.repository.VarieteOliveRepository;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import com.oliveconnect.verger.service.VergerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simule l'alimentation périodique depuis deux systèmes externes (III.2 du
 * cahier des charges) : un référentiel (variétés, pressoirs, ressources) et
 * des données dynamiques (capacité des pressoirs, météo, capteurs de
 * maturité). Lit des fichiers JSON déposés dans un répertoire, contrôle leur
 * conformité élément par élément (un élément invalide est rejeté et
 * journalisé, sans bloquer les autres), puis importe les éléments valides de
 * façon idempotente (clé naturelle : nom de variété/pressoir, libellé de
 * ressource — un élément déjà présent est mis à jour, jamais dupliqué).
 */
@Service
public class DonneeExterneImportService {

    private static final Logger log = LoggerFactory.getLogger(DonneeExterneImportService.class);

    private final DonneeMeteoRepository meteoRepository;
    private final DonneeCapteurMaturiteRepository capteurRepository;
    private final VarieteOliveRepository varieteOliveRepository;
    private final PressoirRepository pressoirRepository;
    private final RessourceRepository ressourceRepository;
    private final VergerRepository vergerRepository;
    private final VergerService vergerService;
    private final UtilisateurRepository utilisateurRepository;
    private final ObjectMapper objectMapper;
    private final Path dataDir;
    private final Map<String, JournalImport> journalParFichier = new ConcurrentHashMap<>();

    public DonneeExterneImportService(
            DonneeMeteoRepository meteoRepository,
            DonneeCapteurMaturiteRepository capteurRepository,
            VarieteOliveRepository varieteOliveRepository,
            PressoirRepository pressoirRepository,
            RessourceRepository ressourceRepository,
            VergerRepository vergerRepository,
            VergerService vergerService,
            UtilisateurRepository utilisateurRepository,
            @Value("${oliveconnect.import.data-dir}") String dataDir
    ) {
        this.meteoRepository = meteoRepository;
        this.capteurRepository = capteurRepository;
        this.varieteOliveRepository = varieteOliveRepository;
        this.pressoirRepository = pressoirRepository;
        this.ressourceRepository = ressourceRepository;
        this.vergerRepository = vergerRepository;
        this.vergerService = vergerService;
        this.utilisateurRepository = utilisateurRepository;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        this.dataDir = Path.of(dataDir);
    }

    /**
     * Résout le verger référencé par un relevé externe : le nom d'un verger
     * n'est pas unique entre agriculteurs, donc la clé naturelle est la paire
     * (vergerNom, agriculteurEmail). Ajoute la raison du rejet à {@code erreurs}
     * si l'agriculteur est inconnu, si aucun verger ne correspond, ou si
     * plusieurs vergers du même agriculteur portent ce nom.
     */
    private Optional<Verger> resoudreVerger(String vergerNom, String agriculteurEmail, List<String> erreurs) {
        Optional<Utilisateur> agriculteur = utilisateurRepository.findByEmail(agriculteurEmail);
        if (agriculteur.isEmpty()) {
            erreurs.add("agriculteur inconnu: " + agriculteurEmail);
            return Optional.empty();
        }
        List<Verger> vergers = vergerRepository.findByNomAndAgriculteurId(vergerNom, agriculteur.get().getId());
        if (vergers.isEmpty()) {
            erreurs.add("verger inconnu: " + vergerNom + " (agriculteur " + agriculteurEmail + ")");
            return Optional.empty();
        }
        if (vergers.size() > 1) {
            erreurs.add("plusieurs vergers correspondent au nom '" + vergerNom + "' pour l'agriculteur " + agriculteurEmail);
            return Optional.empty();
        }
        return Optional.of(vergers.get(0));
    }

    /**
     * Deux sources externes simulées (III.2) : les référentiels (variétés,
     * pressoirs, ressources — identité/attributs stables) et les données
     * dynamiques (capacité des pressoirs, météo, capteurs de maturité —
     * valeurs qui évoluent à chaque passage). Mêmes fichiers déposés dans
     * {@code data-import/}, même planification ; les référentiels sont
     * importés avant les données dynamiques qui les référencent (capacité
     * d'un pressoir) pour qu'un pressoir tout juste créé soit déjà résolvable.
     */
    @Scheduled(cron = "${oliveconnect.import.cron}")
    public void importerPeriodiquement() {
        importerVarietes();
        importerPressoirs();
        importerRessources();
        importerCapacitePressoirs();
        importerMeteo();
        importerCapteursMaturite();
    }

    /**
     * Un seul import au tout premier démarrage ne suffit pas à peupler les
     * écrans (Pressoirs, Ressources) tant que le job planifié (par défaut :
     * toutes les heures) n'est pas passé une première fois. Exécuté une fois
     * après {@code DatabaseBootstrap} (collections/index déjà en place) :
     * {@link ApplicationReadyEvent} se déclenche après tous les
     * SmartInitializingSingleton et ApplicationRunner/CommandLineRunner, donc
     * après la création des collections/index et le seed admin.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void importerAuDemarrage() {
        log.info("Import initial au démarrage de l'application");
        importerPeriodiquement();
    }

    /** Écran admin « Imports » : résultat du dernier import, un par fichier. */
    public List<JournalImport> journalDernierImport() {
        return journalParFichier.values().stream()
                .sorted(Comparator.comparing(JournalImport::fichier))
                .toList();
    }

    public ResultatImport importerVarietes() {
        File fichier = dataDir.resolve("varietes.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier variétés à importer: {}", fichier);
            return fichierAbsent("varietes.json");
        }
        try {
            List<VarieteImportDto> elements = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, VarieteImportDto.class));
            int crees = 0;
            int misAJour = 0;
            List<String> rejets = new ArrayList<>();
            for (VarieteImportDto element : elements) {
                List<String> erreurs = element.erreursConformite();
                if (!erreurs.isEmpty()) {
                    rejeter(rejets, "Variété", element.nom(), erreurs);
                    continue;
                }
                Optional<VarieteOlive> existante = varieteOliveRepository.findByNom(element.nom());
                VarieteOlive variete = existante.orElseGet(VarieteOlive::new);
                variete.setNom(element.nom());
                variete.setTypeHuile(element.typeHuile());
                variete.setPeriodeMaturiteTypique(element.periodeMaturiteTypique());
                varieteOliveRepository.save(variete);
                if (existante.isPresent()) {
                    misAJour++;
                } else {
                    crees++;
                }
            }
            ResultatImport resultat = new ResultatImport(crees, misAJour, 0, rejets);
            return enregistrerJournal("varietes.json", resultat);
        } catch (IOException e) {
            log.error("Échec de l'import variétés depuis {}", fichier, e);
            return echecLecture("varietes.json");
        }
    }

    public ResultatImport importerPressoirs() {
        File fichier = dataDir.resolve("pressoirs.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier pressoirs à importer: {}", fichier);
            return fichierAbsent("pressoirs.json");
        }
        try {
            List<PressoirImportDto> elements = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, PressoirImportDto.class));
            int crees = 0;
            int misAJour = 0;
            List<String> rejets = new ArrayList<>();
            for (PressoirImportDto element : elements) {
                List<String> erreurs = element.erreursConformite();
                if (!erreurs.isEmpty()) {
                    rejeter(rejets, "Pressoir", element.nom(), erreurs);
                    continue;
                }
                Optional<Pressoir> existant = pressoirRepository.findByNom(element.nom());
                Pressoir pressoir = existant.orElseGet(Pressoir::new);
                pressoir.setNom(element.nom());
                pressoir.setLocalisation(new GeoJsonPoint(element.longitude(), element.latitude()));
                pressoir.setCapaciteTotale(element.capaciteTotale());
                if (existant.isEmpty()) {
                    // Pressoir nouvellement créé : capacité disponible = capacité totale.
                    // Un pressoir déjà existant garde sa capacité disponible courante —
                    // c'est capacite-pressoirs.json (donnée dynamique) qui la fait évoluer,
                    // jamais une réimportation du référentiel.
                    pressoir.setCapaciteDisponible(element.capaciteTotale());
                }
                pressoirRepository.save(pressoir);
                if (existant.isPresent()) {
                    misAJour++;
                } else {
                    crees++;
                }
            }
            ResultatImport resultat = new ResultatImport(crees, misAJour, 0, rejets);
            return enregistrerJournal("pressoirs.json", resultat);
        } catch (IOException e) {
            log.error("Échec de l'import pressoirs depuis {}", fichier, e);
            return echecLecture("pressoirs.json");
        }
    }

    public ResultatImport importerRessources() {
        File fichier = dataDir.resolve("ressources.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier ressources à importer: {}", fichier);
            return fichierAbsent("ressources.json");
        }
        try {
            List<RessourceImportDto> elements = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, RessourceImportDto.class));
            int crees = 0;
            int misAJour = 0;
            List<String> rejets = new ArrayList<>();
            for (RessourceImportDto element : elements) {
                List<String> erreurs = element.erreursConformite();
                if (!erreurs.isEmpty()) {
                    rejeter(rejets, "Ressource", element.libelle(), erreurs);
                    continue;
                }
                Optional<Ressource> existante = ressourceRepository.findByLibelle(element.libelle());
                Ressource ressource = existante.orElseGet(Ressource::new);
                ressource.setLibelle(element.libelle());
                ressource.setType(element.typeRessource());
                if (element.attributsSpecifiques() != null) {
                    ressource.setAttributsSpecifiques(element.attributsSpecifiques());
                }
                if (existante.isEmpty()) {
                    // Statut et responsable logistique sont opérationnels, jamais fixés par
                    // le référentiel : une ressource existante garde son état courant.
                    ressource.setStatut(StatutRessource.DISPONIBLE);
                }
                ressourceRepository.save(ressource);
                if (existante.isPresent()) {
                    misAJour++;
                } else {
                    crees++;
                }
            }
            ResultatImport resultat = new ResultatImport(crees, misAJour, 0, rejets);
            return enregistrerJournal("ressources.json", resultat);
        } catch (IOException e) {
            log.error("Échec de l'import ressources depuis {}", fichier, e);
            return echecLecture("ressources.json");
        }
    }

    /** Donnée dynamique : met à jour la capacité disponible d'un pressoir déjà référencé, n'en crée jamais. */
    public ResultatImport importerCapacitePressoirs() {
        File fichier = dataDir.resolve("capacite-pressoirs.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier capacité pressoirs à importer: {}", fichier);
            return fichierAbsent("capacite-pressoirs.json");
        }
        try {
            List<CapacitePressoirImportDto> elements = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, CapacitePressoirImportDto.class));
            int misAJour = 0;
            List<String> rejets = new ArrayList<>();
            for (CapacitePressoirImportDto element : elements) {
                List<String> erreurs = new ArrayList<>(element.erreursConformite());
                Optional<Pressoir> pressoir = erreurs.isEmpty()
                        ? pressoirRepository.findByNom(element.nom())
                        : Optional.empty();
                if (erreurs.isEmpty() && pressoir.isEmpty()) {
                    erreurs.add("pressoir inconnu: " + element.nom());
                } else if (pressoir.isPresent() && element.capaciteDisponible() > pressoir.get().getCapaciteTotale()) {
                    erreurs.add("capaciteDisponible (" + element.capaciteDisponible()
                            + ") dépasse capaciteTotale (" + pressoir.get().getCapaciteTotale() + ")");
                }
                if (!erreurs.isEmpty()) {
                    rejeter(rejets, "Capacité pressoir", element.nom(), erreurs);
                    continue;
                }
                Pressoir trouve = pressoir.orElseThrow();
                trouve.setCapaciteDisponible(element.capaciteDisponible());
                pressoirRepository.save(trouve);
                misAJour++;
            }
            ResultatImport resultat = new ResultatImport(0, misAJour, 0, rejets);
            return enregistrerJournal("capacite-pressoirs.json", resultat);
        } catch (IOException e) {
            log.error("Échec de l'import capacité pressoirs depuis {}", fichier, e);
            return echecLecture("capacite-pressoirs.json");
        }
    }

    private void rejeter(List<String> rejets, String typeElement, String cle, List<String> erreurs) {
        String raison = String.join("; ", erreurs);
        log.warn("{} '{}' rejeté(e) : {}", typeElement, cle, raison);
        rejets.add(cle + " : " + raison);
    }

    /** Journalise le résultat (log + écran admin « Imports ») et le renvoie tel quel. */
    private ResultatImport enregistrerJournal(String fichier, ResultatImport resultat) {
        log.info("Import {} terminé : {} créé(s), {} mis à jour, {} ignoré(s) (doublon), {} rejeté(s)",
                fichier, resultat.crees(), resultat.misAJour(), resultat.ignores(), resultat.rejets().size());
        journalParFichier.put(fichier, new JournalImport(fichier, Instant.now(), resultat));
        return resultat;
    }

    private ResultatImport fichierAbsent(String fichier) {
        ResultatImport resultat = new ResultatImport(0, 0, 0, List.of("fichier introuvable : " + fichier));
        journalParFichier.put(fichier, new JournalImport(fichier, Instant.now(), resultat));
        return resultat;
    }

    private ResultatImport echecLecture(String fichier) {
        ResultatImport resultat = new ResultatImport(0, 0, 0, List.of("échec de lecture du fichier (voir logs serveur)"));
        journalParFichier.put(fichier, new JournalImport(fichier, Instant.now(), resultat));
        return resultat;
    }

    public ResultatImport importerMeteo() {
        File fichier = dataDir.resolve("meteo.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier météo à importer: {}", fichier);
            return fichierAbsent("meteo.json");
        }
        try {
            List<MeteoImportDto> releves = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, MeteoImportDto.class));
            int importes = 0;
            int ignores = 0;
            List<String> rejets = new ArrayList<>();
            for (MeteoImportDto releve : releves) {
                List<String> erreurs = new ArrayList<>(releve.erreursConformite());
                Optional<Verger> verger = erreurs.isEmpty()
                        ? resoudreVerger(releve.vergerNom(), releve.agriculteurEmail(), erreurs)
                        : Optional.empty();
                if (!erreurs.isEmpty()) {
                    rejeter(rejets, "Relevé météo", releve.vergerNom() + "@" + releve.date(), erreurs);
                    continue;
                }
                String vergerId = verger.orElseThrow().getId();
                // Pas d'index unique possible sur une time series (02-schema-nosql.md) :
                // on vérifie l'existence (vergerId + date) avant d'insérer, pour qu'un
                // import rejoué n'insère pas le même relevé en double.
                if (meteoRepository.existsByVergerIdAndDate(vergerId, releve.date())) {
                    ignores++;
                    continue;
                }
                DonneeMeteo donnee = new DonneeMeteo();
                donnee.setVergerId(vergerId);
                donnee.setDate(releve.date());
                donnee.setTemperature(releve.temperature());
                donnee.setPluviometrieMm(releve.pluviometrieMm());
                donnee.setHumidite(releve.humidite());
                meteoRepository.save(donnee);
                importes++;
            }
            // Pas de clé naturelle de mise à jour pour une mesure horodatée : chaque relevé
            // conforme et inédit est une nouvelle insertion, jamais un "créé vs mis à jour".
            return enregistrerJournal("meteo.json", new ResultatImport(importes, 0, ignores, rejets));
        } catch (IOException e) {
            log.error("Échec de l'import météo depuis {}", fichier, e);
            return echecLecture("meteo.json");
        }
    }

    public ResultatImport importerCapteursMaturite() {
        File fichier = dataDir.resolve("capteurs-maturite.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier capteurs à importer: {}", fichier);
            return fichierAbsent("capteurs-maturite.json");
        }
        try {
            List<CapteurMaturiteImportDto> releves = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, CapteurMaturiteImportDto.class));
            int importes = 0;
            int ignores = 0;
            List<String> rejets = new ArrayList<>();
            Set<String> vergersTouches = new HashSet<>();
            for (CapteurMaturiteImportDto releve : releves) {
                List<String> erreurs = new ArrayList<>(releve.erreursConformite());
                Optional<Verger> verger = erreurs.isEmpty()
                        ? resoudreVerger(releve.vergerNom(), releve.agriculteurEmail(), erreurs)
                        : Optional.empty();
                if (!erreurs.isEmpty()) {
                    rejeter(rejets, "Relevé capteur", releve.vergerNom() + "@" + releve.date(), erreurs);
                    continue;
                }
                String vergerId = verger.orElseThrow().getId();
                if (capteurRepository.existsByVergerIdAndDate(vergerId, releve.date())) {
                    ignores++;
                    continue;
                }
                DonneeCapteurMaturite donnee = new DonneeCapteurMaturite();
                donnee.setVergerId(vergerId);
                donnee.setDate(releve.date());
                donnee.setNiveauMaturiteMesure(releve.niveauMaturiteMesure());
                donnee.setCapteurId(releve.capteurId());
                capteurRepository.save(donnee);
                importes++;
                vergersTouches.add(vergerId);
            }
            // Le verger reflète la mesure la plus récente en base (pas seulement celles de cet
            // import), pour rattraper un import précédent qui aurait échoué avant cette étape.
            for (String vergerId : vergersTouches) {
                capteurRepository.findTopByVergerIdOrderByDateDesc(vergerId)
                        .ifPresent(derniere -> vergerService.appliquerMesureMaturite(
                                vergerId, derniere.getNiveauMaturiteMesure(), derniere.getDate()));
            }
            return enregistrerJournal("capteurs-maturite.json", new ResultatImport(importes, 0, ignores, rejets));
        } catch (IOException e) {
            log.error("Échec de l'import capteurs depuis {}", fichier, e);
            return echecLecture("capteurs-maturite.json");
        }
    }
}
