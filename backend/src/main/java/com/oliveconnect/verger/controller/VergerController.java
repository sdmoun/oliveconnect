package com.oliveconnect.verger.controller;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.dto.CreateVergerRequest;
import com.oliveconnect.verger.dto.VergerResponse;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/vergers")
public class VergerController {

    private final VergerService vergerService;

    public VergerController(VergerService vergerService) {
        this.vergerService = vergerService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('AGRICULTEUR','ADMINISTRATEUR')")
    public ResponseEntity<VergerResponse> create(@Valid @RequestBody CreateVergerRequest request) {
        Verger created = vergerService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(VergerResponse.from(created));
    }

    @GetMapping
    public List<VergerResponse> findAll(
            @RequestParam(required = false) String agriculteurId,
            @RequestParam(required = false) StatutVerger statut
    ) {
        List<Verger> vergers;
        if (agriculteurId != null) {
            vergers = vergerService.findByAgriculteur(agriculteurId);
        } else if (statut != null) {
            vergers = vergerService.findByStatut(statut);
        } else {
            vergers = vergerService.findAll();
        }
        return vergers.stream().map(VergerResponse::from).toList();
    }

    /** Carte interactive publique (Visiteur) : positions et statuts, sans données sensibles. */
    @GetMapping("/public/carte")
    public List<VergerResponse> cartePublique() {
        return vergerService.findAll().stream().map(VergerResponse::from).toList();
    }

    @GetMapping("/proches")
    public List<VergerResponse> proches(
            @RequestParam double longitude,
            @RequestParam double latitude,
            @RequestParam(defaultValue = "20") double rayonKm
    ) {
        return vergerService.findProche(longitude, latitude, rayonKm).stream().map(VergerResponse::from).toList();
    }

    @GetMapping("/{id}")
    public VergerResponse findById(@PathVariable String id) {
        return VergerResponse.from(vergerService.findById(id));
    }

    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','CHEF_EQUIPE','ADMINISTRATEUR')")
    public VergerResponse updateStatut(@PathVariable String id, @RequestParam StatutVerger statut) {
        return VergerResponse.from(vergerService.updateStatut(id, statut));
    }

    @PatchMapping("/{id}/maturite")
    @PreAuthorize("hasAnyRole('AGRICULTEUR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public VergerResponse updateMaturite(@PathVariable String id, @RequestParam double niveauMaturite) {
        return VergerResponse.from(vergerService.updateNiveauMaturite(id, niveauMaturite));
    }
}
