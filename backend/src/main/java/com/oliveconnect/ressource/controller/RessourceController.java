package com.oliveconnect.ressource.controller;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.ressource.dto.CreateRessourceRequest;
import com.oliveconnect.ressource.dto.ReserverCreneauRequest;
import com.oliveconnect.ressource.dto.RessourceResponse;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.service.RessourceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ressources")
public class RessourceController {

    private final RessourceService ressourceService;

    public RessourceController(RessourceService ressourceService) {
        this.ressourceService = ressourceService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public ResponseEntity<RessourceResponse> create(@Valid @RequestBody CreateRessourceRequest request) {
        Ressource created = ressourceService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(RessourceResponse.from(created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<RessourceResponse> findAll(@RequestParam(required = false) TypeRessource type,
                                            @RequestParam(required = false) boolean disponiblesSeulement) {
        List<Ressource> ressources;
        if (disponiblesSeulement) {
            ressources = ressourceService.findDisponibles(type);
        } else {
            ressources = type != null ? ressourceService.findByType(type) : ressourceService.findAll();
        }
        return ressources.stream().map(RessourceResponse::from).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public RessourceResponse findById(@PathVariable String id) {
        return RessourceResponse.from(ressourceService.findById(id));
    }

    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public RessourceResponse changerStatut(@PathVariable String id, @RequestParam StatutRessource statut) {
        return RessourceResponse.from(ressourceService.changerStatut(id, statut));
    }

    @PostMapping("/{id}/reserver")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public RessourceResponse reserver(@PathVariable String id, @Valid @RequestBody ReserverCreneauRequest request) {
        return RessourceResponse.from(ressourceService.reserver(id, request));
    }

    @PatchMapping("/{id}/liberer")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public RessourceResponse liberer(@PathVariable String id) {
        return RessourceResponse.from(ressourceService.liberer(id));
    }
}
