package com.oliveconnect.donneeexterne.controller;

import com.oliveconnect.donneeexterne.dto.DetailVergerResponse;
import com.oliveconnect.donneeexterne.dto.DonneeCapteurMaturiteResponse;
import com.oliveconnect.donneeexterne.dto.DonneeMeteoResponse;
import com.oliveconnect.donneeexterne.dto.JournalImportResponse;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.service.DonneeExterneImportService;
import com.oliveconnect.donneeexterne.service.DonneeExterneQueryService;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/donnees-externes")
public class DonneeExterneController {

    private final DonneeExterneQueryService queryService;
    private final DonneeExterneImportService importService;
    private final VergerService vergerService;

    public DonneeExterneController(DonneeExterneQueryService queryService,
                                    DonneeExterneImportService importService,
                                    VergerService vergerService) {
        this.queryService = queryService;
        this.importService = importService;
        this.vergerService = vergerService;
    }

    @GetMapping("/meteo/{vergerId}")
    public List<DonneeMeteoResponse> meteoParVerger(@PathVariable String vergerId) {
        vergerService.findByIdVisible(vergerId);
        return queryService.meteoParVerger(vergerId).stream().map(DonneeMeteoResponse::from).toList();
    }

    @GetMapping("/meteo/{vergerId}/recentes")
    public List<DonneeMeteoResponse> meteoRecente(@PathVariable String vergerId,
                                                   @RequestParam(defaultValue = "10") int limite) {
        vergerService.findByIdVisible(vergerId);
        return queryService.meteoRecente(vergerId, limite).stream().map(DonneeMeteoResponse::from).toList();
    }

    @GetMapping("/meteo/{vergerId}/derniere")
    public DonneeMeteoResponse derniereMeteo(@PathVariable String vergerId) {
        vergerService.findByIdVisible(vergerId);
        DonneeMeteo derniere = queryService.derniereMeteo(vergerId);
        return derniere != null ? DonneeMeteoResponse.from(derniere) : null;
    }

    @GetMapping("/maturite/{vergerId}")
    public List<DonneeCapteurMaturiteResponse> maturiteParVerger(@PathVariable String vergerId) {
        vergerService.findByIdVisible(vergerId);
        return queryService.maturiteParVerger(vergerId).stream().map(DonneeCapteurMaturiteResponse::from).toList();
    }

    @GetMapping("/maturite/{vergerId}/recentes")
    public List<DonneeCapteurMaturiteResponse> maturiteRecente(@PathVariable String vergerId,
                                                                @RequestParam(defaultValue = "10") int limite) {
        vergerService.findByIdVisible(vergerId);
        return queryService.maturiteRecente(vergerId, limite).stream().map(DonneeCapteurMaturiteResponse::from).toList();
    }

    @GetMapping("/maturite/{vergerId}/derniere")
    public DonneeCapteurMaturiteResponse derniereMaturite(@PathVariable String vergerId) {
        vergerService.findByIdVisible(vergerId);
        DonneeCapteurMaturite derniere = queryService.derniereMaturite(vergerId);
        return derniere != null ? DonneeCapteurMaturiteResponse.from(derniere) : null;
    }

    /** Panneau « Détail du verger » : dernière météo + 10 derniers relevés de maturité et de météo. */
    @GetMapping("/verger/{vergerId}/detail")
    public DetailVergerResponse detailVerger(@PathVariable String vergerId) {
        Verger verger = vergerService.findByIdVisible(vergerId);
        DonneeMeteo derniereMeteo = queryService.derniereMeteo(vergerId);
        List<DonneeCapteurMaturiteResponse> dixDerniersMaturite = queryService.maturiteRecente(vergerId, 10)
                .stream().map(DonneeCapteurMaturiteResponse::from).toList();
        List<DonneeMeteoResponse> dixDerniersMeteo = queryService.meteoRecente(vergerId, 10)
                .stream().map(DonneeMeteoResponse::from).toList();
        return DetailVergerResponse.of(
                verger,
                derniereMeteo != null ? DonneeMeteoResponse.from(derniereMeteo) : null,
                dixDerniersMaturite,
                dixDerniersMeteo
        );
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
