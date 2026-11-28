package com.oliveconnect.donneeexterne.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.oliveconnect.donneeexterne.dto.CapteurMaturiteImportDto;
import com.oliveconnect.donneeexterne.dto.MeteoImportDto;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.repository.DonneeCapteurMaturiteRepository;
import com.oliveconnect.donneeexterne.repository.DonneeMeteoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * Simule l'alimentation périodique depuis des systèmes externes (III.2 du
 * cahier des charges) : lit des fichiers JSON déposés dans un répertoire
 * (service météo / capteurs de maturité), contrôle leur conformité, puis
 * insère les mesures valides dans les collections time series.
 */
@Service
public class DonneeExterneImportService {

    private static final Logger log = LoggerFactory.getLogger(DonneeExterneImportService.class);

    private final DonneeMeteoRepository meteoRepository;
    private final DonneeCapteurMaturiteRepository capteurRepository;
    private final ObjectMapper objectMapper;
    private final Path dataDir;

    public DonneeExterneImportService(
            DonneeMeteoRepository meteoRepository,
            DonneeCapteurMaturiteRepository capteurRepository,
            @Value("${oliveconnect.import.data-dir}") String dataDir
    ) {
        this.meteoRepository = meteoRepository;
        this.capteurRepository = capteurRepository;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        this.dataDir = Path.of(dataDir);
    }

    @Scheduled(cron = "${oliveconnect.import.cron}")
    public void importerPeriodiquement() {
        importerMeteo();
        importerCapteursMaturite();
    }

    public int importerMeteo() {
        File fichier = dataDir.resolve("meteo.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier météo à importer: {}", fichier);
            return 0;
        }
        try {
            List<MeteoImportDto> releves = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, MeteoImportDto.class));
            int importes = 0;
            for (MeteoImportDto releve : releves) {
                if (!releve.estConforme()) {
                    log.warn("Relevé météo non conforme ignoré: {}", releve);
                    continue;
                }
                DonneeMeteo donnee = new DonneeMeteo();
                donnee.setVergerId(releve.vergerId());
                donnee.setDate(releve.date());
                donnee.setTemperature(releve.temperature());
                donnee.setPluviometrieMm(releve.pluviometrieMm());
                donnee.setHumidite(releve.humidite());
                meteoRepository.save(donnee);
                importes++;
            }
            log.info("Import météo terminé: {} relevé(s) importé(s)", importes);
            return importes;
        } catch (IOException e) {
            log.error("Échec de l'import météo depuis {}", fichier, e);
            return 0;
        }
    }

    public int importerCapteursMaturite() {
        File fichier = dataDir.resolve("capteurs-maturite.json").toFile();
        if (!fichier.exists()) {
            log.debug("Aucun fichier capteurs à importer: {}", fichier);
            return 0;
        }
        try {
            List<CapteurMaturiteImportDto> releves = objectMapper.readValue(fichier, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, CapteurMaturiteImportDto.class));
            int importes = 0;
            for (CapteurMaturiteImportDto releve : releves) {
                if (!releve.estConforme()) {
                    log.warn("Relevé capteur non conforme ignoré: {}", releve);
                    continue;
                }
                DonneeCapteurMaturite donnee = new DonneeCapteurMaturite();
                donnee.setVergerId(releve.vergerId());
                donnee.setDate(releve.date());
                donnee.setNiveauMaturiteMesure(releve.niveauMaturiteMesure());
                donnee.setCapteurId(releve.capteurId());
                capteurRepository.save(donnee);
                importes++;
            }
            log.info("Import capteurs de maturité terminé: {} relevé(s) importé(s)", importes);
            return importes;
        } catch (IOException e) {
            log.error("Échec de l'import capteurs depuis {}", fichier, e);
            return 0;
        }
    }
}
