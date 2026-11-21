package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.dto.AvancementRequest;
import com.oliveconnect.tournee.dto.PlanifierTourneeRequest;
import com.oliveconnect.utilisateur.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tournees")
public class TourneeController {

    private final TourneeService tourneeService;
    private final UtilisateurService utilisateurService;

    public TourneeController(TourneeService tourneeService, UtilisateurService utilisateurService) {
        this.tourneeService = tourneeService;
        this.utilisateurService = utilisateurService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public ResponseEntity<Tournee> planifier(Authentication authentication,
                                              @Valid @RequestBody PlanifierTourneeRequest request) {
        String responsableId = utilisateurService.findByEmail(authentication.getName()).getId();
        Tournee created = tourneeService.planifier(responsableId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public List<Tournee> findAll(@RequestParam(required = false) StatutTournee statut) {
        return statut != null ? tourneeService.findByStatut(statut) : tourneeService.findAll();
    }

    @GetMapping("/mes-tournees")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public List<Tournee> mesTournees(Authentication authentication) {
        String chefEquipeId = utilisateurService.findByEmail(authentication.getName()).getId();
        return tourneeService.findByChefEquipe(chefEquipeId);
    }

    @GetMapping("/{id}")
    public Tournee findById(@PathVariable String id) {
        return tourneeService.findById(id);
    }

    @PatchMapping("/{id}/demarrer")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public Tournee demarrer(@PathVariable String id) {
        return tourneeService.demarrer(id);
    }

    @PatchMapping("/{id}/avancement")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public Tournee mettreAJourAvancement(@PathVariable String id, @Valid @RequestBody AvancementRequest request) {
        return tourneeService.mettreAJourAvancement(id, request);
    }

    @PatchMapping("/{id}/terminer")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public Tournee terminer(@PathVariable String id) {
        return tourneeService.terminer(id);
    }

    @PatchMapping("/{id}/annuler")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public Tournee annuler(@PathVariable String id) {
        return tourneeService.annuler(id);
    }
}
