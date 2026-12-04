package com.oliveconnect.verger.controller;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.service.DonneeExterneQueryService;
import com.oliveconnect.verger.dto.CreateVergerRequest;
import com.oliveconnect.verger.dto.VergerCartePubliqueResponse;
import com.oliveconnect.verger.dto.VergerResponse;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/vergers")
public class VergerController {

    private final VergerService vergerService;
    private final DonneeExterneQueryService donneeExterneQueryService;

    public VergerController(VergerService vergerService, DonneeExterneQueryService donneeExterneQueryService) {
        this.vergerService = vergerService;
        this.donneeExterneQueryService = donneeExterneQueryService;
    }

    private Instant dateDerniereMesureMaturite(String vergerId) {
        DonneeCapteurMaturite derniere = donneeExterneQueryService.derniereMaturite(vergerId);
        return derniere != null ? derniere.getDate() : null;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('AGRICULTEUR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public ResponseEntity<VergerResponse> create(@Valid @RequestBody CreateVergerRequest request) {
        Verger created = vergerService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(VergerResponse.from(created));
    }

    @GetMapping
    public List<VergerResponse> findAll(
            @RequestParam(required = false) String agriculteurId,
            @RequestParam(required = false) StatutVerger statut
    ) {
        return vergerService.findAllVisibles(agriculteurId, statut).stream()
                .map(v -> VergerResponse.from(v, dateDerniereMesureMaturite(v.getId())))
                .toList();
    }

    /** Carte interactive publique (Visiteur) : positions et statuts, sans données sensibles. */
    @GetMapping("/public/carte")
    public List<VergerCartePubliqueResponse> cartePublique() {
        return vergerService.findAll().stream()
                .map(v -> VergerCartePubliqueResponse.from(v, dateDerniereMesureMaturite(v.getId())))
                .toList();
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
        return VergerResponse.from(vergerService.findByIdVisible(id));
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
