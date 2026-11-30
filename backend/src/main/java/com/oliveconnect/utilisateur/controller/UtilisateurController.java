package com.oliveconnect.utilisateur.controller;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.utilisateur.dto.CreateUtilisateurRequest;
import com.oliveconnect.utilisateur.dto.ReinitialiserMotDePasseRequest;
import com.oliveconnect.utilisateur.dto.UpdateUtilisateurAdminRequest;
import com.oliveconnect.utilisateur.dto.UpdateUtilisateurRequest;
import com.oliveconnect.utilisateur.dto.UtilisateurResponse;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/utilisateurs")
public class UtilisateurController {

    private final UtilisateurService utilisateurService;

    public UtilisateurController(UtilisateurService utilisateurService) {
        this.utilisateurService = utilisateurService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<UtilisateurResponse> create(@Valid @RequestBody CreateUtilisateurRequest request) {
        Utilisateur created = utilisateurService.creerParAdmin(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(UtilisateurResponse.from(created));
    }

    /** Pour un non-ADMINISTRATEUR, les paramètres sont ignorés : seuls les CHEF_EQUIPE actifs sont renvoyés. */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR','RESPONSABLE_COLLECTE','RESPONSABLE_LOGISTIQUE')")
    public List<UtilisateurResponse> findAll(@RequestParam(required = false) RoleUtilisateur role,
                                              @RequestParam(required = false) Boolean actif) {
        return utilisateurService.findAllVisible(role, actif).stream().map(UtilisateurResponse::from).toList();
    }

    @GetMapping("/moi")
    public UtilisateurResponse moi(Authentication authentication) {
        return UtilisateurResponse.from(utilisateurService.findByEmail(authentication.getName()));
    }

    @PutMapping("/moi")
    public UtilisateurResponse updateMoi(Authentication authentication, @Valid @RequestBody UpdateUtilisateurRequest request) {
        Utilisateur moi = utilisateurService.findByEmail(authentication.getName());
        return UtilisateurResponse.from(utilisateurService.update(moi.getId(), request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public UtilisateurResponse findById(@PathVariable String id) {
        return UtilisateurResponse.from(utilisateurService.findById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public UtilisateurResponse update(@PathVariable String id, @Valid @RequestBody UpdateUtilisateurAdminRequest request) {
        return UtilisateurResponse.from(utilisateurService.updateParAdmin(id, request));
    }

    @PatchMapping("/{id}/desactiver")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<Void> desactiver(@PathVariable String id) {
        utilisateurService.setActif(id, false);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/activer")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<Void> activer(@PathVariable String id) {
        utilisateurService.setActif(id, true);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/mot-de-passe")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<Void> reinitialiserMotDePasse(@PathVariable String id,
                                                          @Valid @RequestBody ReinitialiserMotDePasseRequest request) {
        utilisateurService.reinitialiserMotDePasse(id, request.nouveauMotDePasse());
        return ResponseEntity.noContent().build();
    }
}
