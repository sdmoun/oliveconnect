package com.oliveconnect.recolte.controller;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.recolte.dto.CreateRecolteRequest;
import com.oliveconnect.recolte.dto.RecolteResponse;
import com.oliveconnect.recolte.dto.UpdateRecolteRequest;
import com.oliveconnect.recolte.entity.Recolte;
import com.oliveconnect.recolte.service.RecolteService;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/recoltes")
public class RecolteController {

    private final RecolteService recolteService;
    private final UtilisateurService utilisateurService;

    public RecolteController(RecolteService recolteService, UtilisateurService utilisateurService) {
        this.recolteService = recolteService;
        this.utilisateurService = utilisateurService;
    }

    @PostMapping
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public ResponseEntity<RecolteResponse> declarer(Authentication authentication,
                                                     @Valid @RequestBody CreateRecolteRequest request) {
        String agriculteurId = utilisateurService.findByEmail(authentication.getName()).getId();
        Recolte created = recolteService.declarer(agriculteurId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(RecolteResponse.from(created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','CHEF_EQUIPE','ADMINISTRATEUR')")
    public List<RecolteResponse> findAll(@RequestParam(required = false) StatutRecolte statut) {
        List<Recolte> recoltes = statut != null ? recolteService.findByStatut(statut) : recolteService.findAll();
        return recoltes.stream().map(RecolteResponse::from).toList();
    }

    @GetMapping("/mes-recoltes")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public List<RecolteResponse> mesRecoltes(Authentication authentication) {
        String agriculteurId = utilisateurService.findByEmail(authentication.getName()).getId();
        return recolteService.findByAgriculteur(agriculteurId).stream().map(RecolteResponse::from).toList();
    }

    @GetMapping("/{id}")
    public RecolteResponse findById(@PathVariable String id) {
        return RecolteResponse.from(recolteService.findById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public RecolteResponse modifier(Authentication authentication, @PathVariable String id,
                                     @Valid @RequestBody UpdateRecolteRequest request) {
        String agriculteurId = utilisateurService.findByEmail(authentication.getName()).getId();
        return RecolteResponse.from(recolteService.modifier(id, agriculteurId, request));
    }

    @PatchMapping("/{id}/annuler")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public RecolteResponse annuler(Authentication authentication, @PathVariable String id) {
        String agriculteurId = utilisateurService.findByEmail(authentication.getName()).getId();
        return RecolteResponse.from(recolteService.annuler(id, agriculteurId));
    }

    @PatchMapping("/{id}/valider")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public RecolteResponse valider(@PathVariable String id) {
        return RecolteResponse.from(recolteService.valider(id));
    }

    @PatchMapping("/{id}/demarrer")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public RecolteResponse demarrer(@PathVariable String id) {
        return RecolteResponse.from(recolteService.demarrer(id));
    }

    @PatchMapping("/{id}/terminer")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public RecolteResponse terminer(@PathVariable String id, @RequestParam double quantiteRecoltee) {
        return RecolteResponse.from(recolteService.terminer(id, quantiteRecoltee));
    }
}
