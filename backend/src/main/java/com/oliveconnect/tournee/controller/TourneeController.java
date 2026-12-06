package com.oliveconnect.tournee.controller;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.tournee.dto.StatutVergerTerrainRequest;
import com.oliveconnect.tournee.dto.AvancementRequest;
import com.oliveconnect.tournee.dto.ModifierTourneeRequest;
import com.oliveconnect.tournee.dto.PlanifierTourneeRequest;
import com.oliveconnect.tournee.dto.TerminerTourneeRequest;
import com.oliveconnect.tournee.dto.TourneeDetailResponse;
import com.oliveconnect.tournee.dto.TourneeRecevableResponse;
import com.oliveconnect.tournee.dto.TourneeResponse;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.service.TourneeService;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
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
    public ResponseEntity<TourneeResponse> planifier(Authentication authentication,
                                                       @Valid @RequestBody PlanifierTourneeRequest request) {
        String responsableId = utilisateurService.findByEmail(authentication.getName()).getId();
        Tournee created = tourneeService.planifier(responsableId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(TourneeResponse.from(created));
    }

    /** Écran « Tournées » : vue déjà enrichie (chef, récoltes, ressources) — un seul appel. */
    @GetMapping
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public List<TourneeDetailResponse> findAll(
            @RequestParam(required = false) StatutTournee statut,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return tourneeService.findAllDetaille(statut, du, au);
    }

    /** Vue enrichie, comme l'écran « Tournées » : le chef a sur le terrain tout ce dont il a besoin sans appeler /api/recoltes. */
    @GetMapping("/mes-tournees")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public List<TourneeDetailResponse> mesTournees(Authentication authentication) {
        String chefEquipeId = utilisateurService.findByEmail(authentication.getName()).getId();
        return tourneeService.findByChefEquipeDetaille(chefEquipeId);
    }

    /**
     * Dropdown "Tournée" de l'écran Réceptions au pressoir : DTO minimal (id, date, chef,
     * statut), accessible à RESPONSABLE_PRESSOIR sans lui ouvrir GET /api/tournees (réservé
     * à RESPONSABLE_COLLECTE/RESPONSABLE_LOGISTIQUE/ADMINISTRATEUR — moindre privilège).
     * Filtre EN_COURS/TERMINEE appliqué côté serveur (TourneeService.findRecevables), jamais
     * côté Angular — cohérent avec la règle déjà appliquée par
     * ReceptionPressoirService.enregistrer (refus 409 sinon).
     */
    @GetMapping("/recevables")
    @PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
    public List<TourneeRecevableResponse> recevables() {
        return tourneeService.findRecevables();
    }

    /** Écran « Modifier la tournée » : composition actuelle déjà enrichie (noms des vergers, libellés). */
    @GetMapping("/{id}/details")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_LOGISTIQUE','ADMINISTRATEUR')")
    public TourneeDetailResponse details(@PathVariable String id) {
        return tourneeService.findDetailById(id);
    }

    /** Ajout / retrait de récoltes et de ressources sur une tournée encore PLANIFIEE. */
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public TourneeResponse modifier(@PathVariable String id, @Valid @RequestBody ModifierTourneeRequest request) {
        return TourneeResponse.from(tourneeService.modifier(id, request));
    }

    @GetMapping("/{id}")
    public TourneeResponse findById(@PathVariable String id) {
        return TourneeResponse.from(tourneeService.findByIdVisible(id));
    }

    @PatchMapping("/{id}/demarrer")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public TourneeResponse demarrer(@PathVariable String id) {
        return TourneeResponse.from(tourneeService.demarrer(id));
    }

    @PatchMapping("/{id}/avancement")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public TourneeResponse mettreAJourAvancement(@PathVariable String id, @Valid @RequestBody AvancementRequest request) {
        return TourneeResponse.from(tourneeService.mettreAJourAvancement(id, request));
    }

    /** Statut constaté sur le terrain pour un verger de la tournée (voir TourneeService.mettreAJourStatutVerger). */
    @PatchMapping("/{id}/vergers/{vergerId}/statut")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public StatutVerger mettreAJourStatutVerger(@PathVariable String id, @PathVariable String vergerId,
                                                @Valid @RequestBody StatutVergerTerrainRequest request) {
        return tourneeService.mettreAJourStatutVerger(id, vergerId, request.statut(), request.motif()).getStatut();
    }

    @PatchMapping("/{id}/terminer")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')")
    public TourneeResponse terminer(@PathVariable String id, @Valid @RequestBody TerminerTourneeRequest request) {
        return TourneeResponse.from(tourneeService.terminer(id, request));
    }

    @PatchMapping("/{id}/annuler")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public TourneeResponse annuler(@PathVariable String id) {
        return TourneeResponse.from(tourneeService.annuler(id));
    }
}
