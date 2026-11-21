package com.oliveconnect.donneeexterne;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/donnees-externes")
public class DonneeExterneController {

    private final DonneeMeteoRepository meteoRepository;
    private final DonneeCapteurMaturiteRepository capteurRepository;
    private final DonneeExterneImportService importService;

    public DonneeExterneController(DonneeMeteoRepository meteoRepository,
                                    DonneeCapteurMaturiteRepository capteurRepository,
                                    DonneeExterneImportService importService) {
        this.meteoRepository = meteoRepository;
        this.capteurRepository = capteurRepository;
        this.importService = importService;
    }

    @GetMapping("/meteo/{vergerId}")
    public List<DonneeMeteo> meteoParVerger(@PathVariable String vergerId) {
        return meteoRepository.findByVergerIdOrderByDateDesc(vergerId);
    }

    @GetMapping("/meteo/{vergerId}/derniere")
    public DonneeMeteo derniereMeteo(@PathVariable String vergerId) {
        return meteoRepository.findTopByVergerIdOrderByDateDesc(vergerId).orElse(null);
    }

    @GetMapping("/maturite/{vergerId}")
    public List<DonneeCapteurMaturite> maturiteParVerger(@PathVariable String vergerId) {
        return capteurRepository.findByVergerIdOrderByDateDesc(vergerId);
    }

    @GetMapping("/maturite/{vergerId}/derniere")
    public DonneeCapteurMaturite derniereMaturite(@PathVariable String vergerId) {
        return capteurRepository.findTopByVergerIdOrderByDateDesc(vergerId).orElse(null);
    }

    @PostMapping("/importer")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public Map<String, Integer> declencherImportManuel() {
        return Map.of(
                "meteoImportes", importService.importerMeteo(),
                "capteursImportes", importService.importerCapteursMaturite()
        );
    }
}
