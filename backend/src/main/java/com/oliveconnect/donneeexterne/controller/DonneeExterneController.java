package com.oliveconnect.donneeexterne.controller;

import com.oliveconnect.donneeexterne.dto.DonneeCapteurMaturiteResponse;
import com.oliveconnect.donneeexterne.dto.DonneeMeteoResponse;
import com.oliveconnect.donneeexterne.dto.JournalImportResponse;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.service.DonneeExterneImportService;
import com.oliveconnect.donneeexterne.service.DonneeExterneQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    /** Écran admin « Imports » : résultat du dernier import, sans en déclencher un nouveau. */
    @GetMapping("/imports")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public List<JournalImportResponse> dernierImport() {
        return importService.journalDernierImport().stream().map(JournalImportResponse::from).toList();
    }

    /** Bouton « Lancer l'import maintenant » : déclenche tous les imports, renvoie le journal à jour. */
    @PostMapping("/importer")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public List<JournalImportResponse> declencherImportManuel() {
        importService.importerPeriodiquement();
        return importService.journalDernierImport().stream().map(JournalImportResponse::from).toList();
    }
}
