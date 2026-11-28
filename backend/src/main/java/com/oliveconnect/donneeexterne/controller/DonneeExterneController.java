package com.oliveconnect.donneeexterne.controller;

import com.oliveconnect.donneeexterne.dto.DonneeCapteurMaturiteResponse;
import com.oliveconnect.donneeexterne.dto.DonneeMeteoResponse;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.service.DonneeExterneImportService;
import com.oliveconnect.donneeexterne.service.DonneeExterneQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/donnees-externes")
public class DonneeExterneController {

    private final DonneeExterneQueryService queryService;
    private final DonneeExterneImportService importService;

    public DonneeExterneController(DonneeExterneQueryService queryService,
                                    DonneeExterneImportService importService) {
        this.queryService = queryService;
        this.importService = importService;
    }

    @GetMapping("/meteo/{vergerId}")
    public List<DonneeMeteoResponse> meteoParVerger(@PathVariable String vergerId) {
        return queryService.meteoParVerger(vergerId).stream().map(DonneeMeteoResponse::from).toList();
    }

    @GetMapping("/meteo/{vergerId}/derniere")
    public DonneeMeteoResponse derniereMeteo(@PathVariable String vergerId) {
        DonneeMeteo derniere = queryService.derniereMeteo(vergerId);
        return derniere != null ? DonneeMeteoResponse.from(derniere) : null;
    }

    @GetMapping("/maturite/{vergerId}")
    public List<DonneeCapteurMaturiteResponse> maturiteParVerger(@PathVariable String vergerId) {
        return queryService.maturiteParVerger(vergerId).stream().map(DonneeCapteurMaturiteResponse::from).toList();
    }

    @GetMapping("/maturite/{vergerId}/derniere")
    public DonneeCapteurMaturiteResponse derniereMaturite(@PathVariable String vergerId) {
        DonneeCapteurMaturite derniere = queryService.derniereMaturite(vergerId);
        return derniere != null ? DonneeCapteurMaturiteResponse.from(derniere) : null;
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
