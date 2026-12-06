package com.oliveconnect.alerte.controller;

import com.oliveconnect.alerte.dto.AlerteResponse;
import com.oliveconnect.alerte.dto.CreateAlerteRequest;
import com.oliveconnect.alerte.dto.TraiterAlerteRequest;
import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.alerte.dto.AlerteSolutionResponse;
import com.oliveconnect.alerte.service.AlerteSolutionService;
import com.oliveconnect.alerte.service.AlerteVergerService;
import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.recolte.dto.RecolteResponse;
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
@RequestMapping("/api/alertes")
public class AlerteVergerController {

    private final AlerteVergerService alerteService;
    private final UtilisateurService utilisateurService;
    private final RecolteService recolteService;
    private final AlerteSolutionService alerteSolutionService;

    public AlerteVergerController(AlerteVergerService alerteService, UtilisateurService utilisateurService,
                                   RecolteService recolteService, AlerteSolutionService alerteSolutionService) {
        this.alerteService = alerteService;
        this.utilisateurService = utilisateurService;
        this.recolteService = recolteService;
        this.alerteSolutionService = alerteSolutionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public ResponseEntity<AlerteResponse> signaler(Authentication authentication,
                                                    @Valid @RequestBody CreateAlerteRequest request) {
        String agriculteurId = utilisateurService.findByEmail(authentication.getName()).getId();
        AlerteVerger created = alerteService.signaler(agriculteurId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(AlerteResponse.from(created));
    }

    /** File de traitement : sans filtre, triée NOUVELLE d'abord puis les plus récentes (voir AlerteVergerService.findAllPourFile). */
    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','CHEF_EQUIPE','ADMINISTRATEUR')")
    public List<AlerteResponse> findAll(@RequestParam(required = false) StatutAlerte statut) {
        List<AlerteVerger> alertes = statut != null ? alerteService.findByStatut(statut) : alerteService.findAllPourFile();
        return alertes.stream().map(AlerteResponse::from).toList();
    }

    /**
     * Une alerte MATURITE_OPTIMALE propose au responsable de collecte de valider
     * directement les récoltes encore en attente de ce verger, sans repasser par
     * l'écran « File de collecte ».
     */
    @GetMapping("/{id}/recoltes-en-attente")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<RecolteResponse> recoltesEnAttente(@PathVariable String id) {
        AlerteVerger alerte = alerteService.findById(id);
        return recolteService.findEnAttenteParVerger(alerte.getVergerId()).stream().map(RecolteResponse::from).toList();
    }

    /**
     * Solution proposée pour chaque alerte ouverte, selon son type (planifier une
     * tournée, reporter la récolte, contacter l'agriculteur…) — un seul appel pour
     * toute la file, calculé par requêtes groupées.
     */
    @GetMapping("/solutions")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<AlerteSolutionResponse> solutions() {
        return alerteSolutionService.pourAlertesOuvertes().stream().map(AlerteSolutionResponse::from).toList();
    }

    /** Aucune demande de récolte sur le verger : l'agriculteur est invité à en déclarer une. */
    @PostMapping("/{id}/inviter-declaration")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public AlerteResponse inviterDeclaration(Authentication authentication, @PathVariable String id) {
        String responsableId = utilisateurService.findByEmail(authentication.getName()).getId();
        return AlerteResponse.from(alerteService.inviterDeclaration(id, responsableId));
    }

    @GetMapping("/mes-signalements")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public List<AlerteResponse> mesSignalements(Authentication authentication) {
        String agriculteurId = utilisateurService.findByEmail(authentication.getName()).getId();
        return alerteService.findByAgriculteur(agriculteurId).stream().map(AlerteResponse::from).toList();
    }

    @GetMapping("/{id}")
    public AlerteResponse findById(@PathVariable String id) {
        return AlerteResponse.from(alerteService.findByIdVisible(id));
    }

    @PatchMapping("/{id}/traiter")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public AlerteResponse traiter(Authentication authentication, @PathVariable String id,
                                  @Valid @RequestBody TraiterAlerteRequest request) {
        String responsableId = utilisateurService.findByEmail(authentication.getName()).getId();
        return AlerteResponse.from(alerteService.traiter(id, responsableId, request.statut()));
    }
}
