package com.oliveconnect.pressoir;

import com.oliveconnect.pressoir.dto.CreatePressoirRequest;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.utilisateur.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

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
    public ResponseEntity<Pressoir> create(@Valid @RequestBody CreatePressoirRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pressoirService.create(request));
    }

    @GetMapping
    public List<Pressoir> findAll() {
        return pressoirService.findAll();
    }

    @GetMapping("/{id}")
    public Pressoir findById(@PathVariable String id) {
        return pressoirService.findById(id);
    }

    @PostMapping("/{id}/receptions")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
    public ResponseEntity<ReceptionPressoir> enregistrerReception(
            Authentication authentication, @PathVariable String id,
            @Valid @RequestBody CreateReceptionRequest request
    ) {
        String responsableId = utilisateurService.findByEmail(authentication.getName()).getId();
        ReceptionPressoir created = receptionService.enregistrer(id, responsableId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}/receptions")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<ReceptionPressoir> receptionsPressoir(@PathVariable String id) {
        return receptionService.findByPressoir(id);
    }

    @GetMapping("/receptions/par-tournee/{tourneeId}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<ReceptionPressoir> receptionsParTournee(@PathVariable String tourneeId) {
        return receptionService.findByTournee(tourneeId);
    }
}
