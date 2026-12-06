package com.oliveconnect.pressoir.controller;

import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.pressoir.dto.AnnonceCapaciteRequest;
import com.oliveconnect.pressoir.dto.CapaciteJourResponse;
import com.oliveconnect.pressoir.dto.CreatePressoirRequest;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.pressoir.dto.PressoirResponse;
import com.oliveconnect.pressoir.dto.ReceptionPressoirResponse;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.entity.ReceptionPressoir;
import com.oliveconnect.pressoir.service.PressoirService;
import com.oliveconnect.pressoir.service.ReceptionPressoirService;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/pressoirs")
public class PressoirController {

    private final PressoirService pressoirService;
    private final ReceptionPressoirService receptionService;
    private final UtilisateurService utilisateurService;

    public PressoirController(PressoirService pressoirService,
                               ReceptionPressoirService receptionService,
                               UtilisateurService utilisateurService) {
        this.pressoirService = pressoirService;
        this.receptionService = receptionService;
        this.utilisateurService = utilisateurService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<PressoirResponse> create(@Valid @RequestBody CreatePressoirRequest request) {
        Pressoir created = pressoirService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(PressoirResponse.from(created, FuseauMetier.jour(Instant.now()), null));
    }

    /** Pressoirs et leur charge pour le jour demandé (aujourd'hui, fuseau métier, par défaut). */
    @GetMapping
    public List<PressoirResponse> findAll(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate jour) {
        return pressoirService.vuesDuJour(jourOuAujourdhui(jour));
    }

    @GetMapping("/{id}")
    public PressoirResponse findById(@PathVariable String id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate jour) {
        return pressoirService.vueDuJour(id, jourOuAujourdhui(jour));
    }

    private static LocalDate jourOuAujourdhui(LocalDate jour) {
        return jour != null ? jour : FuseauMetier.jour(Instant.now());
    }

    /** Capacité de traitement sur les prochains jours (planning du pressoir et planification des tournées). */
    @GetMapping("/{id}/capacites")
    public List<CapaciteJourResponse> capacites(@PathVariable String id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(defaultValue = "7") int jours) {
        return pressoirService.planning(id, jourOuAujourdhui(du), Math.max(1, Math.min(jours, 31)));
    }

    /** Le responsable du pressoir communique sa capacité pour un jour (son propre pressoir uniquement). */
    @PutMapping("/{id}/capacites/{jour}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
    public CapaciteJourResponse annoncerCapacite(Authentication authentication, @PathVariable String id,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate jour,
            @Valid @RequestBody AnnonceCapaciteRequest request) {
        String pressoirId = receptionService.pressoirPourResponsable(
                utilisateurService.findByEmail(authentication.getName()), id);
        return pressoirService.annoncerCapacite(pressoirId, jour, request.capacite(), request.motif());
    }

    /** Retour à la capacité habituelle pour ce jour. */
    @DeleteMapping("/{id}/capacites/{jour}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
    public CapaciteJourResponse retablirCapacite(Authentication authentication, @PathVariable String id,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate jour) {
        String pressoirId = receptionService.pressoirPourResponsable(
                utilisateurService.findByEmail(authentication.getName()), id);
        return pressoirService.annoncerCapacite(pressoirId, jour, null, null);
    }

    @PostMapping("/{id}/receptions")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
    public ResponseEntity<ReceptionPressoirResponse> enregistrerReception(
            Authentication authentication, @PathVariable String id,
            @Valid @RequestBody CreateReceptionRequest request
    ) {
        Utilisateur utilisateur = utilisateurService.findByEmail(authentication.getName());
        String pressoirId = receptionService.pressoirPourResponsable(utilisateur, id);
        ReceptionPressoir created = receptionService.enregistrer(pressoirId, utilisateur.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ReceptionPressoirResponse.from(created));
    }

    @GetMapping("/{id}/receptions")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<ReceptionPressoirResponse> receptionsPressoir(@PathVariable String id) {
        return receptionService.findByPressoir(id).stream().map(ReceptionPressoirResponse::from).toList();
    }

    @GetMapping("/receptions/par-tournee/{tourneeId}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<ReceptionPressoirResponse> receptionsParTournee(@PathVariable String tourneeId) {
        return receptionService.findByTournee(tourneeId).stream().map(ReceptionPressoirResponse::from).toList();
    }
}
