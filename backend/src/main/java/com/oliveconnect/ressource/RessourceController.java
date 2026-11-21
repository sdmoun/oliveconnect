package com.oliveconnect.ressource;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.ressource.dto.CreateRessourceRequest;
import com.oliveconnect.ressource.dto.ReserverCreneauRequest;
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
    public ResponseEntity<Ressource> create(@Valid @RequestBody CreateRessourceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ressourceService.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<Ressource> findAll(@RequestParam(required = false) TypeRessource type,
                                    @RequestParam(required = false) boolean disponiblesSeulement) {
        if (disponiblesSeulement) {
            return ressourceService.findDisponibles(type);
        }
        return type != null ? ressourceService.findByType(type) : ressourceService.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public Ressource findById(@PathVariable String id) {
        return ressourceService.findById(id);
    }

    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public Ressource changerStatut(@PathVariable String id, @RequestParam StatutRessource statut) {
        return ressourceService.changerStatut(id, statut);
    }

    @PostMapping("/{id}/reserver")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public Ressource reserver(@PathVariable String id, @Valid @RequestBody ReserverCreneauRequest request) {
        return ressourceService.reserver(id, request);
    }

    @PatchMapping("/{id}/liberer")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public Ressource liberer(@PathVariable String id) {
        return ressourceService.liberer(id);
    }
}
