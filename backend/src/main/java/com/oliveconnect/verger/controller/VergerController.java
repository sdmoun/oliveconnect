package com.oliveconnect.verger.controller;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.dto.CreateVergerRequest;
import com.oliveconnect.verger.dto.ParcelleResponse;
import com.oliveconnect.verger.dto.ResumeParcelles;
import com.oliveconnect.verger.dto.VergerCartePubliqueResponse;
import com.oliveconnect.verger.dto.VergerResponse;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/vergers")
public class VergerController {

    private final VergerService vergerService;

    public VergerController(VergerService vergerService) {
        this.vergerService = vergerService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('AGRICULTEUR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public ResponseEntity<VergerResponse> create(@Valid @RequestBody CreateVergerRequest request) {
        Verger created = vergerService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(versReponse(created));
    }

    @GetMapping
    public List<VergerResponse> findAll(
            @RequestParam(required = false) String agriculteurId,
            @RequestParam(required = false) StatutVerger statut
    ) {
        return versReponses(vergerService.findAllVisibles(agriculteurId, statut));
    }

    /** Carte interactive publique (Visiteur) : positions et statuts, sans données sensibles. */
    @GetMapping("/public/carte")
    public List<VergerCartePubliqueResponse> cartePublique() {
        List<Verger> vergers = vergerService.findAll();
        Map<String, ResumeParcelles> resumes = vergerService.resumerParcelles(vergers);
        return vergers.stream()
                .map(v -> VergerCartePubliqueResponse.from(v, resumes.get(v.getId())))
                .toList();
    }

    @GetMapping("/proches")
    public List<VergerResponse> proches(
            @RequestParam double longitude,
            @RequestParam double latitude,
            @RequestParam(defaultValue = "20") double rayonKm
    ) {
        return versReponses(vergerService.findProche(longitude, latitude, rayonKm));
    }

    @GetMapping("/{id}")
    public VergerResponse findById(@PathVariable String id) {
        return versReponse(vergerService.findByIdVisible(id));
    }

    /** Parcelles d'un verger (collection séparée, référencée par vergerId) : même contrôle de propriété que GET /{id}. */
    @GetMapping("/{id}/parcelles")
    public List<ParcelleResponse> parcelles(@PathVariable String id) {
        return vergerService.findParcellesVisibles(id).stream().map(ParcelleResponse::from).toList();
    }

    /** Le chef d'équipe passe par PATCH /api/tournees/{id}/vergers/{vergerId}/statut (limité à sa tournée en cours). */
    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public VergerResponse updateStatut(@PathVariable String id, @RequestParam StatutVerger statut) {
        return versReponse(vergerService.updateStatut(id, statut));
    }

    @PatchMapping("/{id}/maturite")
    @PreAuthorize("hasAnyRole('AGRICULTEUR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public VergerResponse updateMaturite(@PathVariable String id, @RequestParam double niveauMaturite) {
        return versReponse(vergerService.updateNiveauMaturite(id, niveauMaturite));
    }

    private VergerResponse versReponse(Verger verger) {
        return versReponses(List.of(verger)).get(0);
    }

    /** Résumé des parcelles calculé pour toute la liste en une seule agrégation (pas de N+1). */
    private List<VergerResponse> versReponses(List<Verger> vergers) {
        Map<String, ResumeParcelles> resumes = vergerService.resumerParcelles(vergers);
        return vergers.stream().map(v -> VergerResponse.from(v, resumes.get(v.getId()))).toList();
    }
}
