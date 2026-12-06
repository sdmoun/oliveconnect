package com.oliveconnect.ressource.controller;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.ressource.dto.CalendrierRessourceResponse;
import com.oliveconnect.ressource.dto.ChangementStatutResponse;
import com.oliveconnect.ressource.dto.UpdateRessourceRequest;
import com.oliveconnect.ressource.service.ChangementStatut;
import com.oliveconnect.ressource.dto.CreateRessourceRequest;
import com.oliveconnect.ressource.dto.RessourceBenneResponse;
import com.oliveconnect.ressource.dto.DisponibiliteRessourceResponse;
import com.oliveconnect.ressource.dto.RessourceResponse;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.service.RessourceService;
import com.oliveconnect.tournee.service.TourneeService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/ressources")
public class RessourceController {

    private final RessourceService ressourceService;
    private final TourneeService tourneeService;

    public RessourceController(RessourceService ressourceService, TourneeService tourneeService) {
        this.ressourceService = ressourceService;
        this.tourneeService = tourneeService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public ResponseEntity<RessourceResponse> create(@Valid @RequestBody CreateRessourceRequest request) {
        Ressource created = ressourceService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(RessourceResponse.from(created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<RessourceResponse> findAll(@RequestParam(required = false) TypeRessource type) {
        List<Ressource> ressources = type != null ? ressourceService.findByType(type) : ressourceService.findAll();
        return ressources.stream().map(RessourceResponse::from).toList();
    }

    /** Ressources disponibles pour une date donnée : statut physique DISPONIBLE et non mobilisées ce jour-là. */
    @GetMapping("/disponibles")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<RessourceResponse> disponibles(
            @RequestParam(required = false) TypeRessource type,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ressourceService.findDisponibles(type, date).stream().map(RessourceResponse::from).toList();
    }

    /**
     * Toutes les ressources avec leur disponibilité au jour choisi et le motif
     * d'indisponibilité. tourneeExclue : tournée en cours de modification, dont les
     * propres ressources restent sélectionnables.
     */
    @GetMapping("/disponibilite")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<DisponibiliteRessourceResponse> disponibilite(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String tourneeExclue) {
        return ressourceService.disponibilite(date, tourneeExclue).stream()
                .map(DisponibiliteRessourceResponse::from).toList();
    }

    /**
     * Dropdown "Benne" de l'écran Réceptions au pressoir : DTO minimal (id, libelle),
     * accessible à RESPONSABLE_PRESSOIR sans lui ouvrir GET /api/ressources (réservé à
     * RESPONSABLE_LOGISTIQUE/RESPONSABLE_COLLECTE/ADMINISTRATEUR — moindre privilège).
     */
    @GetMapping("/bennes-disponibles")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
    public List<RessourceBenneResponse> bennesDisponibles() {
        return ressourceService.findBennesDisponibles().stream().map(RessourceBenneResponse::from).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public RessourceResponse findById(@PathVariable String id) {
        return RessourceResponse.from(ressourceService.findById(id));
    }

    /** Calendrier d'une ressource : tournées triées par date, reconstruit depuis tournees.ressourcesAffectees. */
    @GetMapping("/{id}/calendrier")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<CalendrierRessourceResponse> calendrier(@PathVariable String id) {
        ressourceService.findById(id);
        return tourneeService.findByRessource(id).stream()
                .map(tournee -> CalendrierRessourceResponse.from(tournee, id))
                .toList();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public RessourceResponse modifier(@PathVariable String id, @Valid @RequestBody UpdateRessourceRequest request) {
        return RessourceResponse.from(ressourceService.modifier(id, request));
    }

    /** Renvoie aussi les tournées à venir qui mobilisent encore la ressource (prévenues si elle devient indisponible). */
    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public ChangementStatutResponse changerStatut(@PathVariable String id, @RequestParam StatutRessource statut) {
        ChangementStatut resultat = ressourceService.changerStatut(id, statut);
        return ChangementStatutResponse.from(resultat.ressource(), resultat.tourneesImpactees());
    }
}
